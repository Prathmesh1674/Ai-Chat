package com.example.AiProject.controller;

import com.example.AiProject.entity.Product;
import com.example.AiProject.repo.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class GeminiWebSocketHandler extends TextWebSocketHandler {


    @Value("${gemini.api.key}")
    private String apiKey;


    @Autowired
    private ProductRepository productRepository;

    private final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent";
    //    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=";


    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        String userInput = message.getPayload().trim().toLowerCase();
        System.out.println("🔹 Original User Input: " + userInput);

        String response;

        if (isEcommerceQuery(userInput)) {
            response = handleEcommerceQuery(userInput);
        } else {
            response = callGeminiForAnswer(userInput);
        }

        session.sendMessage(new TextMessage(response));
    }

    private boolean isEcommerceQuery(String userInput) {
        String[] productCategories = {"ac", "refrigerator", "fridge", "washing machine", "tv", "television"};

        for (String category : productCategories) {
            if (userInput.contains(category) && (userInput.contains("under") || userInput.contains("below"))) {
                return true;
            }
        }
        return false;
    }

    private String handleEcommerceQuery(String userInput) {
        try {
            // Categories to check
            String[] productCategories = {"ac", "refrigerator", "fridge", "washing machine", "tv", "television"};
            String detectedCategory = null;

            for (String category : productCategories) {
                if (userInput.contains(category)) {
                    if (category.equals("fridge")) detectedCategory = "Refrigerator";
                    else if (category.equals("tv") || category.equals("television")) detectedCategory = "Television";
                    else detectedCategory = capitalize(category);
                    break;
                }
            }

            if (detectedCategory == null) {
                return "Sorry, I couldn't identify the product category.";
            }

            // Extract price
            Pattern pricePattern = Pattern.compile("(under|below)\\s*(\\d+)");
            Matcher matcher = pricePattern.matcher(userInput);
            double maxPrice = 50000;  // Default if not found

            if (matcher.find()) {
                maxPrice = Double.parseDouble(matcher.group(2));
            }

            // Query DB for correct category and price
            List<Product> products = productRepository.findByCategoryAndPriceLessThan(detectedCategory, maxPrice);

            System.out.println(products);
            if (products.isEmpty()) {
                return "No " + detectedCategory + " found under ₹" + maxPrice;
            }

            // Correctly format the response
            StringBuilder response = new StringBuilder("Here are some " + detectedCategory + "s under ₹" + maxPrice + ":");
            for (Product product : products) {
                response.append(" || ").append(product.getName())
                        .append(" (₹").append(product.getPrice()).append(")");
            }
            System.out.println(response);
            return response.toString();
        } catch (Exception e) {
            e.printStackTrace();  // For debugging
            return "Error processing your request.";
        }
    }

    private String capitalize(String text) {
        return text.substring(0, 1).toUpperCase() + text.substring(1).toLowerCase();
    }

    private String callGeminiForAnswer(String userInput) {
        try {
            RestTemplate restTemplate = new RestTemplate();

            // ✅ Wrap user input in a valid JSON format
            String jsonPayload = "{ \"contents\": [{ \"parts\": [{ \"text\": \"" + userInput + "\" }]}]}";

            // ✅ Ensure headers are correct
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-goog-api-key", apiKey);

            HttpEntity<String> entity = new HttpEntity<>(jsonPayload, headers);

            // ✅ Correct API URL
            //String url = GEMINI_URL + apiKey;
            String url = GEMINI_URL;
            System.out.println("Gemini API URL: " + GEMINI_URL);
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            System.out.println("🔹 Sent JSON to Gemini: " + jsonPayload);
            System.out.println("🔹 Raw Response from Gemini: " + response.getBody());

            return response.getBody();
        }
        catch (HttpStatusCodeException e) {
            System.out.println("HTTP Status: " + e.getStatusCode());
            System.out.println("Error Response: " + e.getResponseBodyAsString());
            e.printStackTrace();
            return "{\"error\":\"API call failed\"}";
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
            e.printStackTrace();
            return "{\"error\":\"API call failed\"}";
        }

        /*catch (Exception e) {
            System.err.println("❌ API Call Failed: " + e.getMessage());
            System.err.println("HTTP Status: " + e.getStatusCode());
            System.err.println("Response Body: " + e.getResponseBodyAsString());
            e.printStackTrace();
            return "{\"error\":\"API call failed\"}";
        }*/
    }


}
