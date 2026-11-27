package net.lop223.helpdesksystem.service.impl;

import net.lop223.helpdesksystem.dto.request.TicketRequest;
import net.lop223.helpdesksystem.dto.response.TicketResponse;
import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.mapper.TicketMapper;
import net.lop223.helpdesksystem.messaging.TicketEventPublisher;
import net.lop223.helpdesksystem.repository.CategoryRepository;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceAsyncDispatchTest {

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

    @InjectMocks
    private TicketServiceImpl ticketService;

    @Test
    @DisplayName("Створює заявку та запускає публікацію події після commit")
    void create_dispatchesAsyncWorkAndReturnsTicketImmediately() {
        Category category = Category.builder()
                .id(5L)
                .name("Hardware")
                .build();
        TicketRequest request = new TicketRequest();
        request.setTitle("Принтер не працює");
        request.setDescription("Застряг папір");
        request.setPriority(TicketPriority.HIGH);
        request.setCategoryId(5L);

        Ticket savedTicket = new Ticket();
        savedTicket.setCreatedById(1L);
        TicketResponse expectedResponse = new TicketResponse();
        expectedResponse.setId(42L);

        when(categoryRepository.findById(5L)).thenReturn(java.util.Optional.of(category));
        when(userByUsernameLookup.getByUsername("user1"))
                .thenReturn(new UserReference(1L, "user1"));
        when(userByIdLookup.getById(1L))
                .thenReturn(new UserReference(1L, "user1"));
        when(ticketRepository.save(any(Ticket.class))).thenReturn(savedTicket);
        when(ticketMapper.toResponse(savedTicket)).thenReturn(expectedResponse);
        TicketResponse result = ticketService.create(request, "user1");

        assertSame(expectedResponse, result);
        verify(ticketEventPublisher).publishAfterCommit(any());
    }
}