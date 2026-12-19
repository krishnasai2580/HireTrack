package com.hiretrack.controller;

import com.hiretrack.dto.request.PasswordResetRequest;
import com.hiretrack.dto.response.PasswordResetRequestResponse;
import com.hiretrack.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService resets;
    public PasswordResetController(PasswordResetService resets) { this.resets = resets; }

    @PostMapping("/request")
    public PasswordResetRequestResponse request(@Valid @RequestBody PasswordResetRequest request,
            HttpServletRequest servletRequest) {
        return resets.requestReset(request, servletRequest.getRemoteAddr());
    }

}
