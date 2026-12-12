package dev.notetrail.api;

import com.fasterxml.jackson.databind.JsonNode;

public record SearchRequest(String query, JsonNode topK, JsonNode documentId) {
  public SearchRequest(String query, JsonNode topK) {
    this(query, topK, null);
  }
}
