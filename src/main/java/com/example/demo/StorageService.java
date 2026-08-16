package com.example.demo;

import java.io.InputStream;
import java.util.List;

public interface StorageService {

	StorageObject upload(String objectName, InputStream data, long size, String contentType);

	List<StorageObject> list();

	void delete(String objectName);

	String presignedDownloadUrl(String objectName);

}
