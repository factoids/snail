package dev.factoids.snail.auth;

import com.fasterxml.jackson.databind.JsonNode;

public interface UserMapper {

  User map(JsonNode claims);
}
