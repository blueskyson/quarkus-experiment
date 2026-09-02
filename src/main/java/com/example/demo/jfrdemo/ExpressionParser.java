package com.example.demo.jfrdemo;

import io.opentelemetry.instrumentation.annotations.WithSpan;

/**
 * Deliberately naive "tokenizer": walks the expression by repeatedly
 * chopping the first character off via {@link String#substring}, which
 * copies the remaining tail into a new array on every call. Quadratic on
 * purpose — this is the JFR/profiler demo target, not real parsing logic.
 */
public class ExpressionParser {

	@WithSpan("ExpressionParser.parse")
	public int parse(String expression) {
		String remaining = expression;
		int tokenCount = 0;
		while (!remaining.isEmpty()) {
			remaining = remaining.substring(1);
			tokenCount++;
		}
		return tokenCount;
	}

}
