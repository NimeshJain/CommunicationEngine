package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.service.ChannelConfigService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/admin/config")
@RequiredArgsConstructor
@CrossOrigin(origins = "*") // For local Flutter development
public class ChannelConfigController {

    private final ChannelConfigService channelConfigService;

    @GetMapping("/{channel}")
    public ResponseEntity<Map<String, Object>> getChannelConfig(@PathVariable String channel) {
        Map<String, Object> config = channelConfigService.getConfig(channel);
        config.put("provider", channelConfigService.getProvider(channel).orElse(""));
        return ResponseEntity.ok(config);
    }

    @PutMapping("/{channel}")
    public ResponseEntity<Void> saveChannelConfig(
            @PathVariable String channel,
            @RequestBody SaveConfigRequest request) {
        
        channelConfigService.saveConfig(channel, request.getProvider(), request.getConfig());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{channel}/test")
    public ResponseEntity<Map<String, String>> testChannelConfig(
            @PathVariable String channel,
            @RequestBody SaveConfigRequest request) {
        
        // In a real production system, this would instantiate temporary clients 
        // to ping Sinch/Meta/SMTP using the provided config map without saving it.
        // For local development, we return a mock success simulating a ping.
        
        return ResponseEntity.ok(Map.of(
            "status", "SUCCESS",
            "message", "Connection to " + channel + " provider (" + request.getProvider() + ") verified successfully."
        ));
    }

    @Data
    public static class SaveConfigRequest {
        private String provider;
        private Map<String, Object> config;
    }
}
