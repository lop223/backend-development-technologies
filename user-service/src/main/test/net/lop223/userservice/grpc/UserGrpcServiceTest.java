package net.lop223.userservice.grpc;

import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.MetadataUtils;
import net.lop223.usercontract.grpc.GetAllUsersRequest;
import net.lop223.usercontract.grpc.GetAllUsersResponse;
import net.lop223.usercontract.grpc.GetUserByIdRequest;
import net.lop223.usercontract.grpc.GetUserByUsernameRequest;
import net.lop223.usercontract.grpc.UserLookupGrpcServiceGrpc;
import net.lop223.usercontract.grpc.UserMessage;
import net.lop223.userservice.dto.response.AppUserResponse;
import net.lop223.userservice.security.InternalApiTokenValidator;
import net.lop223.userservice.service.AppUserService;
import net.lop223.userservice.utils.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserGrpcServiceTest {

    private static final String VALID_TOKEN = "test-internal-token";

    @Mock
    private AppUserService appUserService;

    private Server server;
    private ManagedChannel channel;
    private UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub authorizedStub;
    private UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub unauthorizedStub;

    @BeforeEach
    void setUp() throws Exception {
        String serverName = InProcessServerBuilder.generateName();
        UserGrpcService grpcService = new UserGrpcService(appUserService);
        InternalTokenGrpcInterceptor tokenInterceptor =
                new InternalTokenGrpcInterceptor(new InternalApiTokenValidator(VALID_TOKEN));

        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(ServerInterceptors.intercept(grpcService, tokenInterceptor))
                .build()
                .start();

        channel = InProcessChannelBuilder.forName(serverName)
                .directExecutor()
                .build();

        Metadata validHeaders = new Metadata();
        validHeaders.put(InternalTokenGrpcInterceptor.INTERNAL_TOKEN_HEADER, VALID_TOKEN);

        authorizedStub = UserLookupGrpcServiceGrpc.newBlockingStub(channel)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(validHeaders));

        unauthorizedStub = UserLookupGrpcServiceGrpc.newBlockingStub(channel);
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

    private static AppUserResponse user(Long id, String username) {
        return new AppUserResponse(
                id,
                username,
                username + "@helpdesk.local",
                username,
                Role.USER,
                LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("getAllUsers повертає список користувачів за валідним токеном")
    void getAllUsers_validToken_returnsUsers() {
        when(appUserService.getAll()).thenReturn(List.of(user(1L, "admin"), user(2L, "agent1")));

        GetAllUsersResponse response = authorizedStub.getAllUsers(GetAllUsersRequest.getDefaultInstance());

        assertEquals(2, response.getUsersCount());
        assertEquals("admin", response.getUsers(0).getUsername());
        assertEquals(2L, response.getUsers(1).getId());
    }

    @Test
    @DisplayName("getUserById повертає користувача, якщо він існує")
    void getUserById_existingUser_returnsUser() {
        when(appUserService.getById(5L)).thenReturn(user(5L, "user1"));

        UserMessage response = authorizedStub.getUserById(
                GetUserByIdRequest.newBuilder().setId(5L).build()
        );

        assertEquals(5L, response.getId());
        assertEquals("user1", response.getUsername());
    }

    @Test
    @DisplayName("getUserById повертає статус NOT_FOUND, якщо користувача не знайдено")
    void getUserById_missingUser_returnsNotFoundStatus() {
        when(appUserService.getById(99L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: 99"));

        StatusRuntimeException ex = assertThrows(
                StatusRuntimeException.class,
                () -> authorizedStub.getUserById(GetUserByIdRequest.newBuilder().setId(99L).build())
        );

        assertEquals(Status.Code.NOT_FOUND, ex.getStatus().getCode());
    }

    @Test
    @DisplayName("getUserById повертає INVALID_ARGUMENT для некоректного ID")
    void getUserById_nonPositiveId_returnsInvalidArgument() {
        StatusRuntimeException ex = assertThrows(
                StatusRuntimeException.class,
                () -> authorizedStub.getUserById(GetUserByIdRequest.newBuilder().setId(0L).build())
        );

        assertEquals(Status.Code.INVALID_ARGUMENT, ex.getStatus().getCode());
    }

    @Test
    @DisplayName("getUserByUsername повертає користувача, якщо він існує")
    void getUserByUsername_existingUser_returnsUser() {
        when(appUserService.getByUsername("agent1")).thenReturn(user(2L, "agent1"));

        UserMessage response = authorizedStub.getUserByUsername(
                GetUserByUsernameRequest.newBuilder().setUsername("agent1").build()
        );

        assertEquals(2L, response.getId());
        assertEquals("agent1", response.getUsername());
    }

    @Test
    @DisplayName("getUserByUsername повертає NOT_FOUND, якщо користувач відсутній")
    void getUserByUsername_missingUser_returnsNotFoundStatus() {
        when(appUserService.getByUsername("ghost"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: ghost"));

        StatusRuntimeException ex = assertThrows(
                StatusRuntimeException.class,
                () -> authorizedStub.getUserByUsername(
                        GetUserByUsernameRequest.newBuilder().setUsername("ghost").build()
                )
        );

        assertEquals(Status.Code.NOT_FOUND, ex.getStatus().getCode());
    }

    @Test
    @DisplayName("getUserByUsername повертає INVALID_ARGUMENT для порожнього username")
    void getUserByUsername_blankUsername_returnsInvalidArgument() {
        StatusRuntimeException ex = assertThrows(
                StatusRuntimeException.class,
                () -> authorizedStub.getUserByUsername(
                        GetUserByUsernameRequest.newBuilder().setUsername("   ").build()
                )
        );

        assertEquals(Status.Code.INVALID_ARGUMENT, ex.getStatus().getCode());
    }

    @Test
    @DisplayName("Відхиляє gRPC-виклик зі статусом UNAUTHENTICATED без X-Internal-Token")
    void callWithoutToken_returnsUnauthenticated() {
        StatusRuntimeException ex = assertThrows(
                StatusRuntimeException.class,
                () -> unauthorizedStub.getAllUsers(GetAllUsersRequest.getDefaultInstance())
        );

        assertEquals(Status.Code.UNAUTHENTICATED, ex.getStatus().getCode());
    }
}