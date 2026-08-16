package com.example.demo;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.ListObjectsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.http.Method;
import io.minio.messages.Item;
import jakarta.annotation.PostConstruct;

@Service
public class MinioStorageService implements StorageService {

	private final MinioClient minioClient;

	@Value("${minio.bucket}")
	private String bucket;

	public MinioStorageService(MinioClient minioClient) {
		this.minioClient = minioClient;
	}

	@PostConstruct
	void init() {
		try {
			boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
			if (!exists) {
				minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
			}
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to initialize MinIO bucket: " + bucket, e);
		}
	}

	@Override
	public StorageObject upload(String objectName, InputStream data, long size, String contentType) {
		try {
			minioClient.putObject(PutObjectArgs.builder()
					.bucket(bucket)
					.object(objectName)
					.stream(data, size, -1)
					.contentType(contentType)
					.build());
			return new StorageObject(objectName, size, Instant.now());
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to upload object: " + objectName, e);
		}
	}

	@Override
	public List<StorageObject> list() {
		try {
			List<StorageObject> objects = new ArrayList<>();
			Iterable<Result<Item>> results = minioClient.listObjects(
					ListObjectsArgs.builder().bucket(bucket).build());
			for (Result<Item> result : results) {
				Item item = result.get();
				Instant lastModified = item.lastModified() != null ? item.lastModified().toInstant() : null;
				objects.add(new StorageObject(item.objectName(), item.size(), lastModified));
			}
			return objects;
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to list objects in bucket: " + bucket, e);
		}
	}

	@Override
	public void delete(String objectName) {
		try {
			minioClient.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectName).build());
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to delete object: " + objectName, e);
		}
	}

	@Override
	public String presignedDownloadUrl(String objectName) {
		try {
			return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
					.method(Method.GET)
					.bucket(bucket)
					.object(objectName)
					.expiry(10, TimeUnit.MINUTES)
					.build());
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to generate presigned URL for object: " + objectName, e);
		}
	}

}
