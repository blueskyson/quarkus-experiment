package com.example.demo;

import java.io.IOException;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/storage")
public class StorageController {

	private final StorageService storageService;

	public StorageController(StorageService storageService) {
		this.storageService = storageService;
	}

	@PostMapping
	public StorageObject upload(@RequestParam("file") MultipartFile file) throws IOException {
		try (var data = file.getInputStream()) {
			return storageService.upload(file.getOriginalFilename(), data, file.getSize(), file.getContentType());
		}
	}

	@GetMapping
	public List<StorageObject> list() {
		return storageService.list();
	}

	@DeleteMapping("/{objectName}")
	public ResponseEntity<Void> delete(@PathVariable String objectName) {
		storageService.delete(objectName);
		return ResponseEntity.noContent().build();
	}

	@GetMapping(value = "/{objectName}/url", produces = MediaType.TEXT_PLAIN_VALUE)
	public String downloadUrl(@PathVariable String objectName) {
		return storageService.presignedDownloadUrl(objectName);
	}

}
