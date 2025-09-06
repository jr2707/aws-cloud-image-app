package com.imageapp.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class ImageService {

    @Autowired
    private S3Client s3Client;

    @Autowired
    private DynamoDbClient dynamoDbClient;

    @Value("${aws.s3.bucket}")
    private String bucketName;

    @Value("${aws.dynamodb.table}")
    private String tableName;

    public String uploadImage(MultipartFile file, String userId) {
        try {
            // Generate unique image ID
            String imageId = UUID.randomUUID().toString();
            String fileName = imageId + getFileExtension(file.getOriginalFilename());
            String s3Key = "images/" + userId + "/" + fileName;

            // Upload to S3
            PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .contentType(file.getContentType())
                .build();

            s3Client.putObject(putRequest, RequestBody.fromInputStream(
                file.getInputStream(), file.getSize()));

            // Store metadata in DynamoDB
            storeImageMetadata(imageId, userId, s3Key, fileName, file.getSize());

            return imageId;

        } catch (Exception e) {
            throw new RuntimeException("Failed to upload image: " + e.getMessage(), e);
        }
    }

    public List<Map<String, Object>> getUserImages(String userId) {
        try {
            QueryRequest queryRequest = QueryRequest.builder()
                .tableName(tableName)
                .indexName("UserIndex")
                .keyConditionExpression("userId = :userId")
                .expressionAttributeValues(Map.of(":userId", 
                    AttributeValue.builder().s(userId).build()))
                .scanIndexForward(false) // Latest first
                .build();

            QueryResponse response = dynamoDbClient.query(queryRequest);

            List<Map<String, Object>> images = new ArrayList<>();
            for (Map<String, AttributeValue> item : response.items()) {
                String s3Key = item.get("s3Key").s();
                String presignedUrl = generatePresignedUrl(s3Key);
                
                Map<String, Object> imageData = new HashMap<>();
                imageData.put("imageId", item.get("imageId").s());
                imageData.put("fileName", item.get("fileName").s());
                imageData.put("uploadDate", item.get("uploadDate").s());
                imageData.put("imageUrl", presignedUrl);
                
                images.add(imageData);
            }

            return images;

        } catch (Exception e) {
            throw new RuntimeException("Failed to get images: " + e.getMessage(), e);
        }
    }

    private void storeImageMetadata(String imageId, String userId, String s3Key, 
                                  String fileName, long fileSize) {
        Map<String, AttributeValue> item = Map.of(
            "imageId", AttributeValue.builder().s(imageId).build(),
            "userId", AttributeValue.builder().s(userId).build(),
            "s3Key", AttributeValue.builder().s(s3Key).build(),
            "fileName", AttributeValue.builder().s(fileName).build(),
            "uploadDate", AttributeValue.builder().s(Instant.now().toString()).build(),
            "fileSize", AttributeValue.builder().n(String.valueOf(fileSize)).build()
        );

        PutItemRequest putRequest = PutItemRequest.builder()
            .tableName(tableName)
            .item(item)
            .build();

        dynamoDbClient.putItem(putRequest);
    }

    private String generatePresignedUrl(String s3Key) {
        try (S3Presigner presigner = S3Presigner.create()) {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(60))
                .getObjectRequest(getObjectRequest)
                .build();

            return presigner.presignGetObject(presignRequest).url().toString();
        }
    }

    private String getFileExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return ".jpg";
        }
        return fileName.substring(fileName.lastIndexOf("."));
    }
}
