package io.wifi.starrailexpress.client.serverlist;

import java.util.List;

/**
 * 官网 /sre-api/servers 返回的一条服务器记录。
 * <p>
 * 这个类只做数据承载，不引用任何客户端/服务端类，方便被网络线程解析。
 */
public record ServerDirectoryEntry(
        String id,
        String name,
        String nameEn,
        String address,
        String group,
        String description,
        List<String> tags,
        String status,
        String minClientVersion) {

    public ServerDirectoryEntry {
        tags = tags == null ? List.of() : List.copyOf(tags);
        status = status == null ? "online" : status;
    }

    public boolean isMaintenance() {
        return "maintenance".equals(status);
    }

    public boolean isHidden() {
        return "hidden".equals(status);
    }

    public boolean isMainGroup() {
        return "main".equals(group);
    }

    public String englishName() {
        return nameEn == null || nameEn.isBlank() ? name : nameEn;
    }
}
