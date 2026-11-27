package net.lop223.helpdesksystem.service.userclient.port;

import net.lop223.helpdesksystem.service.userclient.UserReference;

public interface UserByIdLookup {
    UserReference getById(Long id);
}