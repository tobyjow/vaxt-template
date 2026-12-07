package com.valcub.modules.auth;

import com.valcub.modules.auth.queries.GetCurrentSession;
import com.valcub.modules.auth.repository.AuthAccountMapper;
import com.valcub.modules.auth.repository.AuthAccountMapper.DbUserRecord;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.PermissionDataScopePort;
import com.valcub.vaxt.model.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetCurrentSessionPropertyTest {
    @Test
    void sessionReturnsGrantedMenusAndTheirAncestorsInDirectoryOrder() {
        CurrentUser user = new CurrentUser("user", "account", Set.of(), Map.of());
        AuthAccountMapper accounts = mock(AuthAccountMapper.class);
        when(accounts.findById(user.userId()))
                .thenReturn(new DbUserRecord(user.userId(), user.username(), "", null, null, true));
        MenuReadPort menuRead = mock(MenuReadPort.class);
        GetCurrentSession query = new GetCurrentSession(
                accounts, menuRead, mock(OrganizationReadPort.class), mock(PermissionDataScopePort.class));

        Random random = new Random(20261207L);
        for (int trial = 0; trial < 250; trial++) {
            int size = random.nextInt(1, 31);
            List<MenuSummary> menus = new ArrayList<>();
            List<String> grants = new ArrayList<>();
            for (int i = 1; i <= size; i++) {
                String id = Integer.toString(i);
                String parent = Integer.toString(random.nextInt(size + 2));
                menus.add(new MenuSummary(id, parent, id, "BUTTON", null, "read:" + id,
                        i, true, false, null, false));
                if (random.nextBoolean()) {
                    grants.add(id);
                }
            }
            grants.add(Integer.toString(size + 1));
            Collections.shuffle(menus, random);
            when(menuRead.listAllMenus()).thenReturn(menus);
            when(menuRead.listGrantedMenuIdsByUserId(user.userId())).thenReturn(grants);

            var response = query.handle(user).data();
            assertEquals(ancestorClosure(menus, grants), response.menus(), "trial " + trial);
            assertEquals(menus.stream()
                    .filter(menu -> grants.contains(menu.id()))
                    .map(MenuSummary::permission).sorted().toList(), response.authorities(), "trial " + trial);
        }
    }

    private static List<MenuSummary> ancestorClosure(List<MenuSummary> menus, List<String> grants) {
        Set<String> visible = new HashSet<>(grants);
        boolean changed;
        do {
            changed = false;
            for (MenuSummary menu : menus) {
                if (visible.contains(menu.id())) {
                    changed |= visible.add(menu.parentId());
                }
            }
        } while (changed);
        return menus.stream().filter(menu -> visible.contains(menu.id())).toList();
    }
}
