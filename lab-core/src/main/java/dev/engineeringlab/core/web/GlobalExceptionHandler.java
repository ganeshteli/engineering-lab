package dev.engineeringlab.core.web;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;

@ControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    public ModelAndView handleStatus(ResponseStatusException exception) {
        if (exception.getStatusCode().is4xxClientError()) {
            ModelAndView view = new ModelAndView("error");
            view.setStatus(HttpStatus.valueOf(exception.getStatusCode().value()));
            view.addObject("statusCode", exception.getStatusCode().value());
            view.addObject("message", exception.getReason() == null ? "Request could not be completed." : exception.getReason());
            return view;
        }
        ModelAndView view = new ModelAndView();
        view.setStatus(HttpStatus.valueOf(exception.getStatusCode().value()));
        view.setView(new org.springframework.web.servlet.view.json.MappingJackson2JsonView());
        view.addObject("error", "Request could not be completed.");
        return view;
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleUnexpected(Exception exception) {
        ModelAndView view = new ModelAndView();
        view.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        view.setView(new org.springframework.web.servlet.view.json.MappingJackson2JsonView());
        view.addObject("error", "Internal server error");
        return view;
    }
}
