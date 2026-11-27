package net.lop223.userservice.grpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import net.lop223.usercontract.grpc.GetAllUsersRequest;
import net.lop223.usercontract.grpc.GetAllUsersResponse;
import net.lop223.usercontract.grpc.GetUserByIdRequest;
import net.lop223.usercontract.grpc.GetUserByUsernameRequest;
import net.lop223.usercontract.grpc.UserLookupGrpcServiceGrpc;
import net.lop223.usercontract.grpc.UserMessage;
import net.lop223.userservice.dto.response.AppUserResponse;
import net.lop223.userservice.service.AppUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class UserGrpcService extends UserLookupGrpcServiceGrpc.UserLookupGrpcServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(UserGrpcService.class);

    private final AppUserService userService;

    public UserGrpcService(AppUserService userService) {
        this.userService = userService;
    }

    @Override
    public void getAllUsers(
            GetAllUsersRequest request,
            StreamObserver<GetAllUsersResponse> responseObserver
    ) {
        try {
            List<UserMessage> users = userService.getAll().stream()
                    .map(this::toUserMessage)
                    .toList();

            GetAllUsersResponse response = GetAllUsersResponse.newBuilder()
                    .addAllUsers(users)
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();
        } catch (ResponseStatusException ex) {
            responseObserver.onError(mapResponseStatusException(ex));
        } catch (Exception ex) {
            log.error("Unexpected error during GetAllUsers gRPC call", ex);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    @Override
    public void getUserById(
            GetUserByIdRequest request,
            StreamObserver<UserMessage> responseObserver
    ) {
        try {
            if (request.getId() <= 0) {
                responseObserver.onError(Status.INVALID_ARGUMENT
                        .withDescription("User id must be positive")
                        .asRuntimeException());
                return;
            }

            AppUserResponse user = userService.getById(request.getId());
            responseObserver.onNext(toUserMessage(user));
            responseObserver.onCompleted();
        } catch (ResponseStatusException ex) {
            responseObserver.onError(mapResponseStatusException(ex));
        } catch (Exception ex) {
            log.error("Unexpected error during GetUserById gRPC call", ex);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    @Override
    public void getUserByUsername(
            GetUserByUsernameRequest request,
            StreamObserver<UserMessage> responseObserver
    ) {
        try {
            if (request.getUsername().isBlank()) {
                responseObserver.onError(Status.INVALID_ARGUMENT
                        .withDescription("Username must not be blank")
                        .asRuntimeException());
                return;
            }

            AppUserResponse user = userService.getByUsername(request.getUsername());
            responseObserver.onNext(toUserMessage(user));
            responseObserver.onCompleted();
        } catch (ResponseStatusException ex) {
            responseObserver.onError(mapResponseStatusException(ex));
        } catch (Exception ex) {
            log.error("Unexpected error during GetUserByUsername gRPC call", ex);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Internal server error")
                    .asRuntimeException());
        }
    }

    private UserMessage toUserMessage(AppUserResponse user) {
        return UserMessage.newBuilder()
                .setId(user.id())
                .setUsername(user.username())
                .build();
    }

    private StatusRuntimeException mapResponseStatusException(ResponseStatusException ex) {
        if (ex.getStatusCode().value() == 404) {
            return Status.NOT_FOUND
                    .withDescription(ex.getReason() != null ? ex.getReason() : "User not found")
                    .asRuntimeException();
        }
        return Status.INTERNAL
                .withDescription(ex.getReason() != null ? ex.getReason() : "Unexpected error")
                .asRuntimeException();
    }
}