package com.imageapp.backend.controller;

import com.imageapp.backend.service.ImageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ImageController {

    @Autowired
    private ImageService imageService;

    @PostMapping("/upload")
    public ResponseEntity<?> uploadImage(@RequestParam("file") MultipartFile file,
                                       @RequestParam("userId") String userId) {
        try {
            String imageId = imageService.uploadImage(file, userId);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "imageId", imageId,
                "message", "Image uploaded successfully"
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500)
                .body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/images/{userId}")
    public ResponseEntity<?> getUserImages(@PathVariable String userId) {
        try {
            List<Map<String, Object>> images = imageService.getUserImages(userId);
            return ResponseEntity.ok(images);
        } catch (Exception e) {
            return ResponseEntity.status(500)
                .body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP",
            "timestamp", System.currentTimeMillis()
        ));
    }
}
