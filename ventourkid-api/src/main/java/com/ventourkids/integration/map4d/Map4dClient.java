package com.ventourkids.integration.map4d;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class Map4dClient {

    private final Map4dProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public Map4dClient(Map4dProperties properties, RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.resolvedTimeoutSeconds()))
                .baseUrl(properties.resolvedBaseUrl())
                // Map4D Route currently rejects its own active service key for
                // non-curl user agents with "access_key_not_found". Use the
                // verified compatible client signature for server-side calls.
                .defaultHeader(HttpHeaders.USER_AGENT, "curl/8.0")
                .build();
    }

    public Map<String, Object> autocomplete(String input, Integer size) {
        ensureConfigured();
        try {
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(properties.resolvedAutosuggestPath())
                            .queryParam("text", input)
                            .queryParam("key", properties.apiKey())
                            .build())
                    .retrieve()
                    .body(Map.class);
            return normalizeAutocomplete(response, size);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (RestClientException exception) {
            throw map4dUnavailable();
        }
    }

    public Map<String, Object> details(String placeId) {
        ensureConfigured();
        try {
            String detailPath = properties.resolvedDetailPath();
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(detailPath).queryParam("key", properties.apiKey());
                        if (detailPath.contains("{id}")) {
                            return uriBuilder.build(placeId);
                        }
                        return uriBuilder.queryParam("id", placeId).build();
                    })
                    .retrieve()
                    .body(Map.class);
            return normalizeDetails(response, placeId);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (RestClientException exception) {
            throw map4dUnavailable();
        }
    }

    public Optional<Map4dRouteResponse.Stop> geocodeStop(String name, String query) {
        if (!StringUtils.hasText(query)) {
            return Optional.empty();
        }
        Map<String, Object> autocomplete = autocomplete(query, 1);
        List<?> predictions = listValue(autocomplete.get("predictions"));
        if (predictions == null || predictions.isEmpty()) {
            return Optional.empty();
        }
        Map<?, ?> prediction = mapValue(predictions.get(0));
        if (prediction == null) {
            return Optional.empty();
        }
        String placeId = firstText(prediction, "place_id", "placeId", "id");
        if (!StringUtils.hasText(placeId)) {
            return Optional.empty();
        }

        Map<String, Object> details = details(placeId);
        Map<?, ?> result = mapValue(details.get("result"));
        if (result == null) {
            return Optional.empty();
        }
        Map<?, ?> geometry = mapValue(result.get("geometry"));
        Map<?, ?> location = geometry == null ? null : mapValue(geometry.get("location"));
        Double latitude = location == null ? null : numberValue(firstPresent(location, "lat", "latitude"));
        Double longitude = location == null ? null : numberValue(firstPresent(location, "lng", "lon", "longitude"));
        if (latitude == null || longitude == null) {
            return Optional.empty();
        }
        String stopName = firstNonBlank(name, firstText(result, "name"), firstText(result, "formatted_address"), query);
        return Optional.of(new Map4dRouteResponse.Stop(stopName, latitude, longitude));
    }

    /**
     * Requests Map4D's road route for the supplied ordered stops. The browser
     * receives only the normalized geometry, never the service API key.
     */
    public Map4dRouteResponse route(List<Map4dRouteResponse.Stop> stops) {
        ensureConfigured();
        if (stops == null || stops.size() < 2) {
            return new Map4dRouteResponse(stops == null ? List.of() : List.copyOf(stops), List.of());
        }
        try {
            Map4dRouteResponse.Stop origin = stops.get(0);
            Map4dRouteResponse.Stop destination = stops.get(stops.size() - 1);
            List<Map4dRouteResponse.Stop> waypoints = stops.subList(1, stops.size() - 1);
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(properties.resolvedRoutePath())
                                .queryParam("origin", coordinate(origin))
                                .queryParam("destination", coordinate(destination))
                                .queryParam("mode", "car")
                                .queryParam("optimize", false)
                                .queryParam("key", properties.apiKey());
                        if (!waypoints.isEmpty()) {
                            uriBuilder.queryParam("points", waypoints.stream()
                                    .map(this::coordinate)
                                    .reduce((left, right) -> left + ";" + right)
                                    .orElse(""));
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .body(Map.class);
            return normalizeRoute(response, stops);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (RestClientException exception) {
            throw map4dUnavailable();
        }
    }

    private String coordinate(Map4dRouteResponse.Stop stop) {
        return stop.latitude() + "," + stop.longitude();
    }

    private Map4dRouteResponse normalizeRoute(Map<String, Object> response, List<Map4dRouteResponse.Stop> stops) {
        if (response == null) {
            throw map4dUnavailable();
        }
        ensureProviderOk(response);
        Object result = firstPresent(response, "result", "data");
        Map<?, ?> resultMap = mapValue(result);
        Object routeContainer = resultMap == null ? firstPresent(response, "routes", "route")
                : firstPresent(resultMap, "routes", "route", "paths");
        List<?> routes = listValue(routeContainer);
        if (routes == null && routeContainer instanceof Map<?, ?> routeMap) {
            routes = List.of(routeMap);
        }
        if (routes == null) {
            routes = List.of();
        }
        List<Map4dRouteResponse.Route> normalized = new ArrayList<>();
        for (Object route : routes) {
            Map<?, ?> routeMap = mapValue(route);
            if (routeMap == null) {
                continue;
            }
            List<Map4dRouteResponse.Coordinate> path = extractRoutePath(routeMap);
            if (!path.isEmpty()) {
                normalized.add(new Map4dRouteResponse.Route(
                        path,
                        routeMetricValue(firstPresent(routeMap, "distance", "distanceMeters", "length")),
                        routeMetricValue(firstPresent(routeMap, "duration", "durationSeconds", "time"))));
            }
        }
        return new Map4dRouteResponse(List.copyOf(stops), List.copyOf(normalized));
    }

    private List<Map4dRouteResponse.Coordinate> extractRoutePath(Map<?, ?> route) {
        Object geometry = firstPresent(route, "geometry", "overview_geometry", "overviewPath");
        Map<?, ?> geometryMap = mapValue(geometry);
        Object points = geometryMap == null
                ? firstPresent(route, "coordinates", "path", "points")
                : firstPresent(geometryMap, "coordinates", "path", "points");
        List<?> rawPoints = listValue(points);
        if (rawPoints == null) {
            String encodedPolyline = firstText(route, "overviewPolyline", "overview_polyline");
            if (geometryMap != null) {
                encodedPolyline = firstNonBlank(
                        firstText(geometryMap, "overviewPolyline", "overview_polyline", "encodedPolyline", "points"),
                        encodedPolyline);
            }
            return decodePolyline(encodedPolyline);
        }
        List<Map4dRouteResponse.Coordinate> path = new ArrayList<>();
        for (Object point : rawPoints) {
            Map<?, ?> coordinate = mapValue(point);
            if (coordinate != null) {
                Double lat = numberValue(firstPresent(coordinate, "lat", "latitude"));
                Double lng = numberValue(firstPresent(coordinate, "lng", "lon", "longitude"));
                if (lat != null && lng != null) {
                    path.add(new Map4dRouteResponse.Coordinate(lat, lng));
                }
                continue;
            }
            if (point instanceof List<?> pair && pair.size() >= 2) {
                Double lng = numberValue(pair.get(0));
                Double lat = numberValue(pair.get(1));
                if (lat != null && lng != null) {
                    path.add(new Map4dRouteResponse.Coordinate(lat, lng));
                }
            }
        }
        return path;
    }

    /** Decodes the encoded polyline returned by Map4D's route endpoint. */
    static List<Map4dRouteResponse.Coordinate> decodePolyline(String encoded) {
        if (!StringUtils.hasText(encoded)) {
            return List.of();
        }
        List<Map4dRouteResponse.Coordinate> path = new ArrayList<>();
        int index = 0;
        int latitude = 0;
        int longitude = 0;
        while (index < encoded.length()) {
            int[] latitudeResult = decodePolylineValue(encoded, index);
            if (latitudeResult == null) {
                return List.of();
            }
            index = latitudeResult[1];
            int[] longitudeResult = decodePolylineValue(encoded, index);
            if (longitudeResult == null) {
                return List.of();
            }
            index = longitudeResult[1];
            latitude += latitudeResult[0];
            longitude += longitudeResult[0];
            path.add(new Map4dRouteResponse.Coordinate(latitude / 100_000D, longitude / 100_000D));
        }
        return path;
    }

    private static int[] decodePolylineValue(String encoded, int index) {
        int result = 0;
        int shift = 0;
        while (index < encoded.length()) {
            int value = encoded.charAt(index++) - 63;
            result |= (value & 0x1f) << shift;
            shift += 5;
            if (value < 0x20) {
                return new int[] { (result & 1) != 0 ? ~(result >> 1) : result >> 1, index };
            }
        }
        return null;
    }

    private Double numberValue(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * Map4D Route returns metrics as either a number or an object such as
     * {@code {"text":"9 phút", "value":546}}. ETA needs the numeric value.
     */
    private Double routeMetricValue(Object value) {
        Double direct = numberValue(value);
        if (direct != null) {
            return direct;
        }
        Map<?, ?> metric = mapValue(value);
        return metric == null ? null : numberValue(firstPresent(metric, "value", "meters", "seconds"));
    }

    private Map<String, Object> normalizeAutocomplete(Map<String, Object> response, Integer size) {
        if (response == null) {
            throw map4dUnavailable();
        }
        ensureProviderOk(response);
        Object container = firstPresent(response, "result", "results", "data", "places", "items");
        List<?> source = listValue(container);
        if (source == null && container instanceof Map<?, ?> nested) {
            source = listValue(firstPresent(nested, "places", "items", "results", "data"));
        }
        if (source == null) {
            source = List.of();
        }
        int limit = size == null || size <= 0 ? properties.resolvedDefaultSize() : size;
        List<Map<String, Object>> predictions = new ArrayList<>();
        for (Object item : source) {
            if (predictions.size() >= limit) {
                break;
            }
            Map<?, ?> place = mapValue(item);
            if (place == null) {
                continue;
            }
            String placeId = firstText(place, "id", "placeId", "place_id");
            if (!StringUtils.hasText(placeId)) {
                continue;
            }
            String name = firstText(place, "name", "title");
            String address = firstText(place, "address", "formattedAddress", "formatted_address");
            String description = firstNonBlank(name, address, firstText(place, "description"));
            String secondary = address != null && !address.equals(name) ? address : "";

            Map<String, Object> prediction = new LinkedHashMap<>();
            prediction.put("place_id", placeId);
            prediction.put("description", description != null ? description : "");
            prediction.put("structured_formatting", Map.of(
                    "main_text", firstNonBlank(name, description, ""),
                    "secondary_text", secondary));
            predictions.add(prediction);
        }
        return Map.of("status", predictions.isEmpty() ? "ZERO_RESULTS" : "OK", "predictions", predictions);
    }

    private Map<String, Object> normalizeDetails(Map<String, Object> response, String fallbackPlaceId) {
        if (response == null) {
            throw map4dUnavailable();
        }
        ensureProviderOk(response);
        Map<?, ?> source = mapValue(firstPresent(response, "result", "data", "place"));
        if (source != null && source.get("place") instanceof Map<?, ?> place) {
            source = place;
        }
        if (source == null) {
            source = response;
        }
        Map<?, ?> location = mapValue(firstPresent(source, "location", "position"));
        Map<String, Object> coordinates = new LinkedHashMap<>();
        coordinates.put("lat", firstPresent(source, "lat", "latitude"));
        coordinates.put("lng", firstPresent(source, "lng", "longitude"));
        if (location != null) {
            coordinates.put("lat", firstPresent(location, "lat", "latitude"));
            coordinates.put("lng", firstPresent(location, "lng", "longitude"));
        }

        Map<String, Object> geometry = new LinkedHashMap<>();
        geometry.put("location", coordinates);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("place_id", firstNonBlank(firstText(source, "id", "placeId", "place_id"), fallbackPlaceId));
        result.put("name", firstText(source, "name", "title"));
        result.put("formatted_address", firstText(source, "address", "formattedAddress", "formatted_address"));
        result.put("geometry", geometry);
        return Map.of("status", "OK", "result", result);
    }

    private void ensureConfigured() {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new AppException(
                    "MAP4D_NOT_CONFIGURED",
                    "Map4D API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void ensureProviderOk(Map<String, Object> response) {
        String code = firstText(response, "code", "status");
        if (!StringUtils.hasText(code) || isOkCode(code)) {
            return;
        }
        throw new AppException(
                "MAP4D_REQUEST_FAILED",
                firstNonBlank(firstText(response, "message", "error_message", "error"), "Map4D trả về lỗi."),
                HttpStatus.BAD_GATEWAY);
    }

    private boolean isOkCode(String code) {
        String normalized = code.trim();
        return "ok".equalsIgnoreCase(normalized)
                || "success".equalsIgnoreCase(normalized)
                || "OK".equals(normalized)
                || "200".equals(normalized);
    }

    private Map<?, ?> mapValue(Object value) {
        return value instanceof Map<?, ?> map ? map : null;
    }

    private List<?> listValue(Object value) {
        return value instanceof List<?> list ? list : null;
    }

    private Object firstPresent(Map<?, ?> source, String... keys) {
        for (String key : keys) {
            if (source.containsKey(key)) {
                return source.get(key);
            }
        }
        return null;
    }

    private String firstText(Map<?, ?> source, String... keys) {
        Object value = firstPresent(source, keys);
        return value == null ? null : value.toString();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private AppException map4dUnavailable() {
        return new AppException(
                "MAP4D_UNAVAILABLE",
                "Không thể kết nối Map4D.",
                HttpStatus.BAD_GATEWAY);
    }

    private AppException mapHttpError(RestClientResponseException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            return new AppException(
                    "MAP4D_RATE_LIMITED",
                    providerErrorMessage(exception, "Map4D API key đã hết quota hoặc bị rate limit."),
                    HttpStatus.TOO_MANY_REQUESTS);
        }
        if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
            return new AppException(
                    "MAP4D_AUTH_FAILED",
                    providerErrorMessage(exception, "Map4D API key không hợp lệ hoặc không có quyền truy cập."),
                    HttpStatus.BAD_GATEWAY);
        }
        return new AppException(
                "MAP4D_REQUEST_FAILED",
                providerErrorMessage(exception, "Map4D trả về lỗi."),
                HttpStatus.BAD_GATEWAY);
    }

    private String providerErrorMessage(RestClientResponseException exception, String fallback) {
        String body = exception.getResponseBodyAsString();
        if (!StringUtils.hasText(body)) {
            return fallback;
        }
        try {
            Map<?, ?> parsed = objectMapper.readValue(body, Map.class);
            String message = firstText(parsed, "message", "error_message", "error");
            if (StringUtils.hasText(message)) {
                return fallback + " Map4D trả về: " + message;
            }
        } catch (Exception ignored) {
            // Keep provider diagnostics best-effort; never fail error handling itself.
        }
        return fallback;
    }

    private SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return requestFactory;
    }
}
