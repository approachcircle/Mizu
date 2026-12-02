package net.approachcircle.plugin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;

public class TranslationClient {
    private static final Logger logger = PluginLogger.getPluginLogger();
    private static final String api_key = "";
    private static final String host = "http://127.0.0.1";

    public static final List<String> languagesToTranslate = List.of(
            "pt",
            "en",
            "pl",
            "ro",
            "fr",
            "cs",
            "de"
    );

    private static String request(String path, byte[] buffer) {
        URI uri;
        try {
            uri = new URI(host + ":5080/" + path);
        } catch (java.net.URISyntaxException e) {
            Utils.error(e, "translation API URL is malformed");
            return null;
        }
        HttpURLConnection connection;
        try {
            connection = (HttpURLConnection) uri.toURL().openConnection();
        } catch (IOException e) {
            Utils.error(e, "failed to open connection for translation API");
            return null;
        }
        try {
            connection.setRequestMethod("POST");
        } catch (ProtocolException e) {
            Utils.error(e, "error in underlying protocol");
            return null;
        }
        connection.setDoOutput(true);
        connection.setDoInput(true);
        connection.addRequestProperty("Content-Type", "application/json");
        connection.setFixedLengthStreamingMode(buffer.length);
        try {
            connection.connect();
        } catch (IOException e) {
            Utils.error(e, "failed to connect to translation API");
            return null;
        }
        try (OutputStream stream = connection.getOutputStream()) {
            stream.write(buffer);
        } catch (IOException e) {
            Utils.error(e, "failed to write buffer to translation API");
            return null;
        }
        StringBuilder response;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
            response = new StringBuilder();
            String responseLine;
            while ((responseLine = br.readLine()) != null) {
                response.append(responseLine.trim());
            }
        } catch (IOException e) {
            Utils.error(e, "failed to read response from translation API");
            return null;
        }
        connection.disconnect();
        return response.toString();
    }

    public static boolean serverIsHealthy() {
        URI uri;
        try {
            uri = new URI(host + ":5080/health");
        } catch (java.net.URISyntaxException e) {
            Utils.error(e, "translation API URL is malformed");
            return false;
        }
        HttpURLConnection connection;
        try {
            connection = (HttpURLConnection) uri.toURL().openConnection();
        } catch (IOException e) {
            Utils.error(e, "failed to open connection for translation API");
            return false;
        }
        try {
            connection.setRequestMethod("GET");
        } catch (ProtocolException e) {
            Utils.error(e, "error in underlying protocol");
            return false;
        }
        connection.setDoOutput(true);
        try {
            connection.connect();
        } catch (IOException e) {
            Utils.error(e, "failed to connect to translation API");
            return false;
        }
        StringBuilder response;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
            response = new StringBuilder();
            String responseLine;
            while ((responseLine = br.readLine()) != null) {
                response.append(responseLine.trim());
            }
        } catch (IOException e) {
            Utils.error(e, "failed to read response from translation API");
            return false;
        }
        connection.disconnect();
        return response.toString().equals("ok");
    }

    public static String translate(String message, String from, String to) {
        // auto-detect language to translate from, then decide what to translate to
        byte[] buffer = String.format(
                "{\"q\":\"%s\", \"source\":\"%s\", \"target\":\"%s\", \"format\":\"text\", \"alternatives\":0, \"api_key\":\"%s\"}",
                message,
                from,
                to,
                api_key
        ).getBytes(StandardCharsets.UTF_8);
        String response = request("translate", buffer);
        ObjectMapper mapper = new ObjectMapper();
        TranslationResponse jsonResponse;
        try {
            jsonResponse = mapper.readValue(response, new TypeReference<>(){});
        } catch (JsonProcessingException e) {
            Utils.error(e, "failed to parse response from translation API");
            return null;
        }
        return jsonResponse.translatedText;
    }

    public static String detect(String message) {
        // TODO: cleanse/escape backslashes
        //auto-detect language to translate from, then decide what to translate to
        byte[] buffer = String.format(
                "{\"q\":\"%s\"}",
                message
        ).getBytes(StandardCharsets.UTF_8);
        String response = request("detect", buffer);
        ObjectMapper mapper = new ObjectMapper();
        DetectionResponse[] jsonResponse;
        try {
            jsonResponse = mapper.readValue(response, new TypeReference<>(){});
        } catch (JsonProcessingException e) {
            Utils.error(e, "failed to parse response from translation API");
            return null;
        }
        if (jsonResponse.length == 1) {
            // if the API detects spanish, it's definitely portuguese instead
            // obviously in future, you'd wanna hedge a bet on the locale of the player
            // the message is coming from to make an informed decision
            // but for now, its DEFINITELY portuguese
            if (jsonResponse[0].language.equalsIgnoreCase("es")) {
                jsonResponse[0].language = "pt";
            }
        }
        // the API may return multiple languages that the message could be
        // so we filter by the languages we support
        DetectionResponse[] supportedDetections = Arrays.stream(jsonResponse).filter(
                (item) -> languagesToTranslate.contains(item.language)
        ).toArray(DetectionResponse[]::new);
        if (supportedDetections.length == 0) {
            PluginLogger.getPluginLogger().warning("message does not match any of our supported detections");
            return null;
        }
        if (supportedDetections.length == 1) {
            return supportedDetections[0].language;
        }
        DetectionResponse strongest = supportedDetections[0];
        for (DetectionResponse detection : supportedDetections) {
            logger.info(String.format("%s, confidence %d", detection.language, detection.confidence));
            // then pick the language we're most confident in
            if (detection.confidence > strongest.confidence) {
                strongest = detection;
            }
        }
        logger.info(String.format("chose %s", strongest.language));
        return strongest.language;
    }
}
