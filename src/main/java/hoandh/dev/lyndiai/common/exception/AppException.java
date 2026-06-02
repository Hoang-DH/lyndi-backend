package hoandh.dev.lyndiai.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class AppException extends RuntimeException {
    private final HttpStatus status;
    private final int errorCode;

    public AppException(HttpStatus status, int errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public AppException(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.errorCode = status.value();
    }
}
