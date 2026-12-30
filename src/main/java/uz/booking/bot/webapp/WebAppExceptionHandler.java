package uz.booking.bot.webapp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import uz.booking.bot.service.BookingConflictException;

@Slf4j
@RestControllerAdvice(assignableTypes = WebAppController.class)
public class WebAppExceptionHandler {

    @ExceptionHandler(WebAppAuthException.class)
    public ResponseEntity<WebAppDtos.ErrorResponse> handleAuth(WebAppAuthException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new WebAppDtos.ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<WebAppDtos.ErrorResponse> handleMissingHeader(MissingRequestHeaderException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new WebAppDtos.ErrorResponse("Mini App ni Telegram bot ichidan oching."));
    }

    @ExceptionHandler(BookingConflictException.class)
    public ResponseEntity<WebAppDtos.ErrorResponse> handleConflict(BookingConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new WebAppDtos.ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<WebAppDtos.ErrorResponse> handleForbidden(SecurityException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new WebAppDtos.ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, MethodArgumentNotValidException.class})
    public ResponseEntity<WebAppDtos.ErrorResponse> handleBadRequest(Exception ex) {
        String msg = ex instanceof MethodArgumentNotValidException
                ? "Ma'lumotlar to'liq yoki to'g'ri kiritilmagan."
                : ex.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new WebAppDtos.ErrorResponse(msg));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<WebAppDtos.ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Mini App API xatoligi", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new WebAppDtos.ErrorResponse("Kutilmagan server xatoligi. Birozdan so'ng urinib ko'ring."));
    }
}
