package ru.rs.jopds.catalog.page;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Адреса страниц списка ({@link PageLinks}) — для постраничной навигации
 * на страницах с книгами
 */
@ControllerAdvice(annotations = Controller.class)
public class PagerAdvice {

    @ModelAttribute("pageLinks")
    public PageLinks pageLinks(HttpServletRequest request) {
        return new PageLinks(request.getRequestURI(), request.getQueryString());
    }
}
