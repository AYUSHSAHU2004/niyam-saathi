package com.niyamsaathi.orchestrator;

import com.niyamsaathi.orchestrator.rules.InvalidFactException;
import com.niyamsaathi.orchestrator.session.NoResultYetException;
import com.niyamsaathi.orchestrator.session.SessionNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns expected problems into the Error of the contract. Messages never repeat what the user sent. */
@RestControllerAdvice
class ErrorHandler {

    record Error(String message) {
    }

    @ExceptionHandler(org.springframework.web.client.RestClientException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Error aiServiceDown() {
        return new Error("The AI service could not read the message. Please type the answer to the question instead.");
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error invalidFact(InvalidFactException e) {
        return new Error(e.getMessage());
    }

    @ExceptionHandler({SessionNotFoundException.class, NoResultYetException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Error notFound(RuntimeException e) {
        return new Error(e.getMessage());
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    Error tooLarge() {
        return new Error("The file is larger than 10 MB");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error unreadable() {
        return new Error("The request does not fit the contract in docs/api/orchestrator.yaml");
    }
}
