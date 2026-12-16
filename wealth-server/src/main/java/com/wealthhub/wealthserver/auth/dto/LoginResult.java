package com.wealthhub.wealthserver.auth.dto;

public record LoginResult(String accessToken, String tokenType, long expiresIn, String username) {}
