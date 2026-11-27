package net.lop223.helpdesksystem.service.userclient.http;

import net.lop223.helpdesksystem.service.userclient.UserReference;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;

@HttpExchange("/internal/users")
public interface UserHttpExchangeClient {

    @GetExchange
    List<UserReference> getAll();

    @GetExchange("/{id}")
    UserReference getById(@PathVariable("id") Long id);

    @GetExchange("/by-username/{username}")
    UserReference getByUsername(@PathVariable("username") String username);
}