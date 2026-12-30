package com.hep.qa.auth;

import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一认证 OAuth state 的一次性存储（5 分钟有效）。
 *
 * <p>当前为单实例内存存储，与现有单镜像部署匹配；若未来多实例部署需改为共享存储。</p>
 */
@Component
public class OAuthStateStore {

    private static final long TTL_MS = 5 * 60 * 1000L;

    private final Map<String, Entry> states = new ConcurrentHashMap<String, Entry>();

    public String create(String redirect) {
        cleanup();
        String state = UUID.randomUUID().toString().replace("-", "");
        states.put(state, new Entry(redirect, System.currentTimeMillis() + TTL_MS));
        return state;
    }

    /** 消费 state，返回授权前保存的跳转目标；不存在/过期/重复使用时返回 null */
    public String consume(String state) {
        cleanup();
        if (state == null || state.trim().isEmpty()) {
            return null;
        }
        Entry entry = states.remove(state.trim());
        if (entry == null || entry.expiresAt < System.currentTimeMillis()) {
            return null;
        }
        return entry.redirect;
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Entry>> iterator = states.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().expiresAt < now) {
                iterator.remove();
            }
        }
    }

    private static final class Entry {
        private final String redirect;
        private final long expiresAt;

        private Entry(String redirect, long expiresAt) {
            this.redirect = redirect;
            this.expiresAt = expiresAt;
        }
    }
}
