package dev.notetrail.api;

import com.fasterxml.jackson.databind.JsonNode;

public record SearchRequest(
    String query, JsonNode topK, JsonNode documentId, JsonNode maxPerDocument, JsonNode matchAll) {
  public SearchRequest(String query, JsonNode topK, JsonNode documentId, JsonNode maxPerDocument) {
    this(query, topK, documentId, maxPerDocument, null);
  }

  public SearchRequest(String query, JsonNode topK, JsonNode documentId) {
    this(query, topK, documentId, null);
  }

  public SearchRequest(String query, JsonNode topK) {
    this(query, topK, null);
  }
}
