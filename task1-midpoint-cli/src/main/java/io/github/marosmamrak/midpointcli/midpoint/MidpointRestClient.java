package io.github.marosmamrak.midpointcli.midpoint;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import io.github.marosmamrak.midpointcli.user.Problem;
import io.github.marosmamrak.midpointcli.user.ProblemListener;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException.AccessDenied;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Base64;

final class MidpointRestClient {

    private static final int OK = 200;
    private static final int NO_CONTENT = 204;
    private static final int HANDLED_ERROR = 240;
    private static final int PARTIAL_ERROR = 250;
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int CONFLICT = 409;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final ObjectMapper json = new ObjectMapper();
    private final URI restApi;
    private final String authorization;
    private final ProblemListener problems;

    MidpointRestClient(String midpointUrl, String username, String password, ProblemListener problems) {
        this.restApi = URI.create(withoutTrailingSlashes(midpointUrl) + "/ws/rest/");
        this.authorization = basicAuthorization(username, password);
        this.problems = problems;
    }

    JsonNode post(String path, Object body) {
        JsonNode response = send("POST", path, body);
        if (response.isMissingNode()) {
            throw new UserDirectoryException(
                    "midPoint at " + restApi + " did not answer with JSON; is that the midPoint URL?");
        }
        return response;
    }

    void patch(String path, Object body) {
        send("PATCH", path, body);
    }

    private JsonNode send(String method, String path, Object body) {
        try {
            return checked(http.send(request(method, path, body), BodyHandlers.ofString()));
        } catch (IOException e) {
            throw new UserDirectoryException("Cannot reach midPoint at " + restApi + ": " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UserDirectoryException("Interrupted while waiting for midPoint", e);
        }
    }

    private HttpRequest request(String method, String path, Object body) throws JsonProcessingException {
        return HttpRequest.newBuilder(restApi.resolve(path))
                .header("Authorization", authorization)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .method(method, BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
    }

    private JsonNode checked(HttpResponse<String> response) {
        JsonNode body = parsed(response.body());
        String message = body.path("object").path("message").asText("");
        switch (response.statusCode()) {
            case OK, NO_CONTENT -> { }
            case HANDLED_ERROR -> problems.onProblem(Problem.HANDLED_ERROR,
                    withMessage("midPoint hit an error and fixed it (HTTP 240).", message));
            case PARTIAL_ERROR -> problems.onProblem(Problem.PARTIAL_ERROR,
                    withMessage("midPoint completed the operation only in part (HTTP 250).", message));
            case UNAUTHORIZED -> throw new AccessDenied(
                    withMessage("midPoint did not accept the username or password (HTTP 401).", message));
            case FORBIDDEN -> throw new AccessDenied(
                    withMessage("The midPoint user is not authorized for this operation (HTTP 403).", message));
            case CONFLICT -> throw new UserDirectoryException(withMessage(
                    "midPoint refused the change: a conflicting object or a policy violation (HTTP 409).", message));
            default -> throw new UserDirectoryException(withMessage(
                    "midPoint returned HTTP " + response.statusCode() + ".", redirectHintOr(response, message)));
        }
        return body;
    }

    private static String redirectHintOr(HttpResponse<String> response, String midpointMessage) {
        return response.headers().firstValue("Location")
                .map("It redirects to %s; check the midPoint URL."::formatted)
                .orElse(midpointMessage);
    }

    private static String withMessage(String summary, String midpointMessage) {
        return (summary + " " + midpointMessage).strip();
    }

    private JsonNode parsed(String body) {
        try {
            return json.readTree(body);
        } catch (JsonProcessingException notJson) {
            return MissingNode.getInstance();
        }
    }

    private static String withoutTrailingSlashes(String url) {
        return url.replaceAll("/+$", "");
    }

    private static String basicAuthorization(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(UTF_8));
    }
}
