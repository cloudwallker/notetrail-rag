package dev.notetrail.service;

import com.fasterxml.jackson.databind.JsonNode;
import dev.notetrail.api.ApiValidationException;

public final class RequestValues {
  private RequestValues() {}

  public static Long documentId(JsonNode value) {
    if (value == null || value.isNull()) {
      return null;
    }
    if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
      throw new ApiValidationException("documentId 必须是正整数。");
    }
    return value.longValue();
  }

  public static int maxPerDocument(JsonNode value) {
    if (value == null || value.isNull()) {
      return 10;
    }
    if (!value.isIntegralNumber()
        || !value.canConvertToInt()
        || value.intValue() < 1
        || value.intValue() > 10) {
      throw new ApiValidationException("maxPerDocument 必须是 1 到 10 之间的整数。");
    }
    return value.intValue();
  }

  public static boolean matchAll(JsonNode value) {
    if (value == null || value.isNull()) {
      return false;
    }
    if (!value.isBoolean()) {
      throw new ApiValidationException("matchAll 必须是布尔值。");
    }
    return value.booleanValue();
  }

  public static int topK(JsonNode value) {
    if (value == null || value.isNull()) {
      return 5;
    }
    if (!value.isIntegralNumber() || !value.canConvertToInt()) {
      throw new ApiValidationException("topK 必须是整数。");
    }
    int topK = value.intValue();
    if (topK < 1 || topK > 10) {
      throw new ApiValidationException("topK 必须在 1 到 10 之间。");
    }
    return topK;
  }
}
