package net.lop223.userservice.grpc;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import net.lop223.userservice.security.InternalApiTokenValidator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class InternalTokenGrpcInterceptor implements ServerInterceptor {

    public static final Metadata.Key<String> INTERNAL_TOKEN_HEADER =
            Metadata.Key.of("X-Internal-Token", Metadata.ASCII_STRING_MARSHALLER);

    private final InternalApiTokenValidator tokenValidator;

    public InternalTokenGrpcInterceptor(InternalApiTokenValidator tokenValidator) {
        this.tokenValidator = tokenValidator;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next
    ) {
        String suppliedToken = headers.get(INTERNAL_TOKEN_HEADER);
        try {
            tokenValidator.validate(suppliedToken);
            return next.startCall(call, headers);
        } catch (ResponseStatusException ex) {
            call.close(
                    Status.UNAUTHENTICATED.withDescription("Invalid internal API token"),
                    new Metadata()
            );
            return new ServerCall.Listener<>() {
            };
        }
    }
}