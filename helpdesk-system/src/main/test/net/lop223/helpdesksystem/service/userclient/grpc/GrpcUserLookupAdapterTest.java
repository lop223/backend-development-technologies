package net.lop223.helpdesksystem.service.userclient.grpc;

import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import net.lop223.usercontract.grpc.GetAllUsersRequest;
import net.lop223.usercontract.grpc.GetAllUsersResponse;
import net.lop223.usercontract.grpc.GetUserByIdRequest;
import net.lop223.usercontract.grpc.GetUserByUsernameRequest;
import net.lop223.usercontract.grpc.UserLookupGrpcServiceGrpc;
import net.lop223.usercontract.grpc.UserMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GrpcUserLookupAdapterTest {

    private Server server;
    private ManagedChannel channel;
    private FakeUserGrpcService fakeService;
    private GrpcUserLookupAdapter adapter;

    @BeforeEach
    void setUp() throws Exception {
        String serverName = InProcessServerBuilder.generateName();
        fakeService = new FakeUserGrpcService();

        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(fakeService)
                .build()
                .start();

        channel = InProcessChannelBuilder.forName(serverName)
                .directExecutor()
                .build();

        Metadata headers = new Metadata();
        headers.put(Metadata.Key.of("X-Internal-Token", Metadata.ASCII_STRING_MARSHALLER), "secret");

        var stub = UserLookupGrpcServiceGrpc.newBlockingStub(channel)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));

        adapter = new GrpcUserLookupAdapter(stub, Duration.ofMillis(150));
    }

    @AfterEach
    void tearDown() {
        if (channel != null) {
            channel.shutdownNow();
        }
        if (server != null) {
            server.shutdownNow();
        }
    }

    @Test
    @DisplayName("getAll повертає список користувачів через gRPC")
    void getAll_ok_returnsUsers() {
        List<UserReference> users = adapter.getAll();

        assertEquals(2, users.size());
        assertEquals(new UserReference(1L, "admin"), users.get(0));
    }

    @Test
    @DisplayName("getById повертає користувача через gRPC")
    void getById_ok_returnsUser() {
        UserReference user = adapter.getById(5L);

        assertEquals(new UserReference(5L, "user1"), user);
    }

    @Test
    @DisplayName("getByUsername повертає користувача через gRPC")
    void getByUsername_ok_returnsUser() {
        UserReference user = adapter.getByUsername("agent1");

        assertEquals(new UserReference(2L, "agent1"), user);
    }

    @Test
    @DisplayName("gRPC NOT_FOUND перетворюється на ResourceNotFoundException")
    void getById_notFound_throwsResourceNotFoundException() {
        fakeService.forcedError.set(Status.NOT_FOUND.withDescription("Missing"));

        assertThrows(ResourceNotFoundException.class, () -> adapter.getById(99L));
    }

    @Test
    @DisplayName("gRPC INTERNAL перетворюється на RemoteServiceUnavailableException")
    void getByUsername_internalError_throwsRemoteServiceUnavailableException() {
        fakeService.forcedError.set(Status.INTERNAL.withDescription("Boom"));

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getByUsername("agent1"));
    }

    @Test
    @DisplayName("Перевищення deadline перетворюється на RemoteServiceUnavailableException")
    void getById_deadlineExceeded_throwsRemoteServiceUnavailableException() {
        fakeService.delayMillis = 300;

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getById(5L));
    }

    @Test
    @DisplayName("Недоступний gRPC-сервер перетворюється на RemoteServiceUnavailableException")
    void getAll_serverShutdown_throwsRemoteServiceUnavailableException() {
        server.shutdownNow();

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getAll());
    }

    @Test
    @DisplayName("Null id або username кидає ResourceNotFoundException без звернення до мережі")
    void nullInputs_throwResourceNotFoundException() {
        assertThrows(ResourceNotFoundException.class, () -> adapter.getById(null));
        assertThrows(ResourceNotFoundException.class, () -> adapter.getByUsername(null));
    }

    private static class FakeUserGrpcService extends UserLookupGrpcServiceGrpc.UserLookupGrpcServiceImplBase {
        final AtomicReference<Status> forcedError = new AtomicReference<>();
        volatile long delayMillis = 0;

        @Override
        public void getAllUsers(
                GetAllUsersRequest request,
                StreamObserver<GetAllUsersResponse> responseObserver
        ) {
            if (checkDelayAndError(responseObserver)) {
                return;
            }
            responseObserver.onNext(GetAllUsersResponse.newBuilder()
                    .addUsers(UserMessage.newBuilder().setId(1L).setUsername("admin").build())
                    .addUsers(UserMessage.newBuilder().setId(2L).setUsername("agent1").build())
                    .build());
            responseObserver.onCompleted();
        }

        @Override
        public void getUserById(
                GetUserByIdRequest request,
                StreamObserver<UserMessage> responseObserver
        ) {
            if (checkDelayAndError(responseObserver)) {
                return;
            }
            responseObserver.onNext(UserMessage.newBuilder().setId(request.getId()).setUsername("user1").build());
            responseObserver.onCompleted();
        }

        @Override
        public void getUserByUsername(
                GetUserByUsernameRequest request,
                StreamObserver<UserMessage> responseObserver
        ) {
            if (checkDelayAndError(responseObserver)) {
                return;
            }
            responseObserver.onNext(UserMessage.newBuilder().setId(2L).setUsername(request.getUsername()).build());
            responseObserver.onCompleted();
        }

        private boolean checkDelayAndError(StreamObserver<?> observer) {
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            Status error = forcedError.get();
            if (error != null) {
                observer.onError(error.asRuntimeException());
                return true;
            }
            return false;
        }
    }
}