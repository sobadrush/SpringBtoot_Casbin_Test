package com.roger.springbtoot_casbin_test.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/HelloController")
public class HelloController {

    @GetMapping(path = "/sayHello", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> hello() {
        // use ResponseEntity to return a response with status code 200 and body json "Hello World"
        return ResponseEntity.ok(Map.of("message", "Hello World"));
    }

    @GetMapping(path = "/api_001", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> api001() {
        return ResponseEntity.ok(Map.of("message", "API 001"));
    }

    @GetMapping(path = "/api_002", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> api002() {
        return ResponseEntity.ok(Map.of("message", "API 002"));
    }

    @GetMapping(path = "/api_003", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> api003() {
        return ResponseEntity.ok(Map.of("message", "API 003"));
    }

}
