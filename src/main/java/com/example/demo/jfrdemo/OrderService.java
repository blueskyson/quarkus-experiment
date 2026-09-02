package com.example.demo.jfrdemo;

import java.util.List;

import org.springframework.stereotype.Service;

import io.opentelemetry.instrumentation.annotations.WithSpan;

/**
 * Profiling/tracing demo endpoint's entry point — not real business logic.
 * See {@link ExpressionParser} for why this is slow on purpose.
 */
@Service
public class OrderService {

	private final RuleEngine ruleEngine = new RuleEngine();

	@WithSpan("OrderService.calculatePrice")
	public long calculatePrice() {
		String rule = "x".repeat(60_000);
		List<String> rules = List.of(rule, rule, rule);

		long start = System.nanoTime();
		ruleEngine.evaluate(rules);
		return (System.nanoTime() - start) / 1_000_000;
	}

}
