package com.securebank.auth.web;

import com.securebank.auth.config.AuthProperties;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

/**
 * Returns browser-facing errors to the SPA instead of Spring's whitelabel page.
 *
 * <p>The motivating case is OIDC RP-initiated logout ({@code /connect/logout}): when the browser
 * session and the supplied {@code id_token_hint} refer to different users (which can happen after
 * switching accounts), Spring Authorization Server rejects the request and forwards to {@code /error}.
 * Without this, the user would be stranded on a whitelabel page rather than returned to the app.
 * API/JSON callers still receive the original status code.
 */
@Controller
public class SpaErrorController implements ErrorController {

    private final String spaBaseUrl;

    public SpaErrorController(AuthProperties properties) {
        List<String> origins = properties.corsAllowedOrigins();
        this.spaBaseUrl = (origins == null || origins.isEmpty()) ? "" : origins.get(0);
    }

    @RequestMapping("/error")
    public Object handleError(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        boolean browser = accept != null && accept.contains("text/html");
        Object originalUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        boolean fromLogout = originalUri != null && originalUri.toString().startsWith("/connect/logout");

        if (browser && fromLogout && !spaBaseUrl.isBlank()) {
            // A logout that errored (typically a session/id_token_hint user mismatch): the local SPA
            // session is already cleared, so just send the user back to the app.
            return "redirect:" + spaBaseUrl + "/";
        }

        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = (status instanceof Integer value) ? value : HttpStatus.INTERNAL_SERVER_ERROR.value();
        return ResponseEntity.status(code).build();
    }
}
