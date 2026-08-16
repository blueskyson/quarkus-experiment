package com.example.demo;

import java.time.Instant;

public record StorageObject(String name, long size, Instant lastModified) {
}
