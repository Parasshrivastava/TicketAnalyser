package com.Rps.TicketAnalyser.ExceptionHandler;


import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.logging.Logger;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Turns exceptions into clean JSON error responses instead of stack traces.
     *
     * ProblemDetail is Spring's built-in implementation of RFC 9457
     * ("Problem Details for HTTP APIs"): a standard error JSON with
     * type, title, status and detail fields.
     */

    public static final Logger log = Logger.getLogger(GlobalExceptionHandler.class.getName());


    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex){
                String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, errors);
        pd.setTitle("Invalid ticket");
        return pd;
    }


    /**
     * 400: the body isn't valid JSON at all (missing quote, trailing comma...).
     * Needed because the catch-all RuntimeException handler below would
     * otherwise wrongly turn this client mistake into a 502.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request body is not valid JSON");
        pd.setTitle("Malformed request");
        return pd;
    }

    /** 502: we reached the model but couldn't get a usable answer. */
    @ExceptionHandler(AnalysisFailedException.class)
    public ProblemDetail handleAnalysisFailed(AnalysisFailedException ex) {
        log.warning("Analysis failed: {}"+ ex.getMessage());
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, ex.getMessage());
        pd.setTitle("Ticket analysis failed");
        return pd;
    }

}
