package com.example.demo.jfrdemo;

import java.util.List;

import io.opentelemetry.instrumentation.annotations.WithSpan;

public class RuleEngine {

	private final ExpressionParser parser = new ExpressionParser();

	@WithSpan("RuleEngine.evaluate")
	public int evaluate(List<String> rules) {
		int total = 0;
		for (String rule : rules) {
			total += parser.parse(rule);
		}
		return total;
	}

}
