package net.lop223.helpdesksystem.service.userclient.grpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import net.lop223.usercontract.grpc.GetAllUsersRequest;
import net.lop223.usercontract.grpc.GetAllUsersResponse;
import net.lop223.usercontract.grpc.GetUserByIdRequest;
import net.lop223.usercontract.grpc.GetUserByUsernameRequest;
import net.lop223.usercontract.grpc.UserLookupGrpcServiceGrpc;
import net.lop223.usercontract.grpc.UserMessage;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
@RequiredArgsConstructor
public class GrpcUserLookupAdapter implements UserByIdLookup, UserByUsernameLookup, UsersDirectoryLookup {

    private final UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub blockingStub;
    private final Duration deadline;

    @Override
    public List<UserReference> getAll() {
        GetAllUsersResponse response = execute("getAllUsers", () ->
                stubWithDeadline().getAllUsers(GetAllUsersRequest.getDefaultInstance())
        );
        return response.getUsersList().stream()
                .map(this::toUserReference)
                .toList();
    }

    @Override
    public UserReference getById(Long id) {
        if (id == null) {
            throw new ResourceNotFoundException("User not found: null");
        }
        UserMessage response = execute("getUserById(" + id + ")", () ->
                stubWithDeadline().getUserById(
                        GetUserByIdRequest.newBuilder().setId(id).build()
                )
        );
        return toUserReference(response);
    }

    @Override
    public UserReference getByUsername(String username) {
        if (username == null) {
            throw new ResourceNotFoundException("User not found: null");
        }
        UserMessage response = execute("getUserByUsername(" + username + ")", () ->
                stubWithDeadline().getUserByUsername(
                        GetUserByUsernameRequest.newBuilder().setUsername(username).build()
                )
        );
        return toUserReference(response);
    }

    private UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub stubWithDeadline() {
        return blockingStub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);
    }

    private UserReference toUserReference(UserMessage message) {
        return new UserReference(message.getId(), message.getUsername());
    }

    private <T> T execute(String operation, Supplier<T> call) {
        try {
            return call.get();
        } catch (StatusRuntimeException ex) {
            Status.Code code = ex.getStatus().getCode();
            if (code == Status.Code.NOT_FOUND) {
                throw new ResourceNotFoundException("User not found during gRPC " + operation, ex);
            }
            log.warn("gRPC error calling user-service during {}: status={}", operation, ex.getStatus(), ex);
            throw new RemoteServiceUnavailableException(
                    "User service is unavailable via gRPC (" + code + ") during " + operation,
                    ex
            );
        }
    }
}