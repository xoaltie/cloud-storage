package com.github.xoaltie.cloudstorage.controller.handler;

import com.github.xoaltie.cloudstorage.dto.response.ErrorResponseDto;
import com.github.xoaltie.cloudstorage.exception.InvalidResourcePathException;
import com.github.xoaltie.cloudstorage.exception.ResourceAlreadyExistsException;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponseDto handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        return new ErrorResponseDto(e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponseDto handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String message = getErrorMessage(e);
        return new ErrorResponseDto(message);
    }

    @ExceptionHandler(InvalidResourcePathException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponseDto handleInvalidResourcePathException(InvalidResourcePathException e) {
        return new ErrorResponseDto(e.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponseDto handleResourceNotFoundException(ResourceNotFoundException e) {
        return new ErrorResponseDto(e.getMessage());
    }

    @ExceptionHandler(ResourceAlreadyExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponseDto handleResourceAlreadyExistsException(ResourceAlreadyExistsException e) {
        return new ErrorResponseDto(e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponseDto handleException(Exception e) {
        log.error("Unhandled exception", e);
        return new ErrorResponseDto("Internal server error");
    }

    private static @NonNull String getErrorMessage(MethodArgumentNotValidException e) {
        List<ObjectError> errors = e.getAllErrors();
        StringBuilder message = new StringBuilder();

        for (ObjectError error : errors) {
            if (error instanceof FieldError fieldError) {
                message.append(fieldError.getField()).append(": ").append(fieldError.getDefaultMessage()).append("; ");
            } else {
                message.append(error.getDefaultMessage()).append("; ");
            }
        }
        message.replace(message.length() - 2, message.length(), "");
        return message.toString();
    }
}
