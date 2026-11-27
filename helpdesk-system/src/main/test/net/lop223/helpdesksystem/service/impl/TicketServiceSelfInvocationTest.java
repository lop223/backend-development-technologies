package net.lop223.helpdesksystem.service.impl;

import net.lop223.helpdesksystem.dto.response.TicketResponse;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.mapper.TicketMapper;
import net.lop223.helpdesksystem.messaging.TicketEventPublisher;
import net.lop223.helpdesksystem.repository.CategoryRepository;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.service.TicketService;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.utils.aspect.MaskSensitiveDataAspect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceSelfInvocationUnitTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private UserByIdLookup userByIdLookup;
    @Mock
    private UserByUsernameLookup userByUsernameLookup;
    @Mock
    private TicketMapper ticketMapper;
    @Mock
    private TicketEventPublisher ticketEventPublisher;

    private TicketService ticketServiceProxy;

    private final String RAW_DESCRIPTION = "Secret card: 1111-2222-3333-4444";

    @BeforeEach
    void setUp() {
        TicketServiceImpl targetService = new TicketServiceImpl(
                ticketRepository, categoryRepository, userByIdLookup, userByUsernameLookup,
                ticketMapper, ticketEventPublisher
        );

        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(targetService);
        proxyFactory.addAspect(new MaskSensitiveDataAspect());
        this.ticketServiceProxy = proxyFactory.getProxy();

        Ticket mockTicket = new Ticket();
        mockTicket.setId(1L);
        mockTicket.setCreatedById(1L);
        mockTicket.setDescription(RAW_DESCRIPTION);

        TicketResponse mockResponse = new TicketResponse();
        mockResponse.setId(1L);
        mockResponse.setDescription(RAW_DESCRIPTION);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(mockTicket));
        when(ticketMapper.toResponse(any())).thenReturn(mockResponse);
        when(userByIdLookup.getById(1L)).thenReturn(new UserReference(1L, "user1"));
    }

    @Test
    @DisplayName("Сценарій 1: Зовнішній виклик іде через Проксі -> Аспект СПРАЦЬОВУЄ")
    void externalInvocation_shouldTriggerAspectAndMaskData() {
        TicketResponse result = ticketServiceProxy.getById(1L);

        assertNotNull(result);
        assertNotEquals(RAW_DESCRIPTION, result.getDescription());
        assertTrue(result.getDescription().contains("********"),
                "Опис повинен бути замаскований аспектом");
    }

    @Test
    @DisplayName("Сценарій 2: Самовиклик (this.getById()) оминає Проксі -> Аспект НЕ СПРАЦЬОВУЄ")
    void selfInvocation_shouldBypassProxyAndNOTTriggerAspect() {
        List<TicketResponse> batch = ticketServiceProxy.getTicketsBatch(List.of(1L));

        assertNotNull(batch);
        assertEquals(1, batch.size());

        TicketResponse result = batch.get(0);

        assertEquals(RAW_DESCRIPTION, result.getDescription(),
                "Через self-invocation проксі оминається, тому опис НЕ повинен змінитись");
        assertFalse(result.getDescription().contains("[CONFIDENTIAL DATA MASKED]"));
    }
}