package com.microide.backend.system.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Routes friendly SPA paths (`/admin`, `/portal`) and Play/App Store compliance pages (`/privacy`, `/account-deletion`). */
@Controller
class WebUiController {

    @GetMapping({"/admin", "/admin/", "/portal", "/portal/"})
    String forwardToWebUi() {
        return "forward:/index.html";
    }

    @GetMapping({"/privacy", "/privacy/", "/account-deletion", "/account-deletion/"})
    String forwardToPrivacy() {
        return "forward:/privacy.html";
    }
}
