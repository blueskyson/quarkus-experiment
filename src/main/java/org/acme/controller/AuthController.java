package org.acme.controller;

import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeIn;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;
import org.eclipse.microprofile.openapi.annotations.security.SecuritySchemes;

import jakarta.ws.rs.Path;

@Path("/auth")
@SecuritySchemes(value = {
        @SecurityScheme(securitySchemeName = "sso-url", type = SecuritySchemeType.APIKEY, apiKeyName = "sso-url", in = SecuritySchemeIn.HEADER),
        @SecurityScheme(securitySchemeName = "sso-token", type = SecuritySchemeType.APIKEY, apiKeyName = "sso-token", in = SecuritySchemeIn.HEADER)
})
@SecurityRequirement(name = "sso-url")
@SecurityRequirement(name = "sso-token")
public class AuthController {
    
}
