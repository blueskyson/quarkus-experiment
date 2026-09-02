package com.example.demo.jfrdemo;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JfrDemoController {

	private final OrderService orderService;

	public JfrDemoController(OrderService orderService) {
		this.orderService = orderService;
	}

	@GetMapping("/jfr-demo/slow")
	public Map<String, Object> slow() {
		long elapsedMs = orderService.calculatePrice();
		return Map.of("elapsedMs", elapsedMs);
	}

}
