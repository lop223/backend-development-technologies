package net.lop223.helpdesksystem.service.userclient.port;

import net.lop223.helpdesksystem.service.userclient.UserReference;

import java.util.List;

public interface UsersDirectoryLookup {
    List<UserReference> getAll();
}