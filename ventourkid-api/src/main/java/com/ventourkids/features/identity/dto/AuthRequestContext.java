package com.ventourkids.features.identity.dto;

/**
 * Represents the context of an authentication request, including the IP address
 * and user agent.
 *
 * @param ipAddress the IP address from which the request originated
 * @param userAgent the user agent string of the client making the request
 */
public record AuthRequestContext(
                String ipAddress,
                String userAgent) {
}
