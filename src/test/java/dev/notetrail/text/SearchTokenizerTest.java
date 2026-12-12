package dev.notetrail.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SearchTokenizerTest {
  @Test
  void normalizesCompatibilityFormsBeforeTokenization() {
    var tokenizer = new SearchTokenizer();
    assertEquals(tokenizer.tokenize("Java 12 中文"), tokenizer.tokenize("Ｊａｖａ １２ 中文"));
    assertEquals(tokenizer.tokenize("café"), tokenizer.tokenize("cafe\u0301"));
  }
}
