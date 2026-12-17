package io.wifi.starrailexpress.chat;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.chat.RoleChatPhases;
import java.util.Locale;
import java.text.Normalizer;
import java.util.Set;

/** Blocks a small, server-side list of abusive chat terms before broadcast. */
public final class ChatFilter {
    private static final Set<String> BLOCKED_TERMS = Set.of(
            "死妈",
            "死马",
            "你妈",
            "你母",
            "你爹",
            "你爸",
            "傻逼",
            "傻b",
            "shabi",
            "傻比",
            "沙比",
            "煞笔",
            "煞逼",
            "傻吊",
            "沙雕",
            "煞雕",
            "蠢货",
            "蠢猪",
            "笨蛋",
            "妈的",
            "他妈的",
            "妈逼",
            "妈了个逼",
            "你妈的",
            "操你妈",
            "草泥马",
            "日你妈",
            "去你妈",
            "cnm",
            "nmsl",
            "叼毛",
            "屌毛",
            "吊毛",
            "鸡巴",
            "鸡掰",
            "鸡儿",
            "狗日的",
            "狗东西",
            "狗屎",
            "王八蛋",
            "杂种",
            "畜生",
            "出生",
            "人渣",
            "贱人",
            "婊子",
            "废物",
            "废柴",
            "脑残",
            "脑瘫",
            "弱智",
            "智障",
            "神经病",
            "有病",
            "垃圾",
            "垃圾人",
            "无脑",
            "滚蛋",
            "去死"
    );

    private ChatFilter() {
    }

    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(RoleChatPhases.CHAT_BAN_PHASE, (message, sender, ignoredBound) -> {
            String content = message.signedContent();
            if (!containsBlockedTerm(content)) {
                return true;
            }

            sender.sendSystemMessage(Component.literal("消息包含不文明用语，已屏蔽发送。"));
            return false;
        });
    }

    private static boolean containsBlockedTerm(String content) {
        if (content == null || content.isEmpty()) {
            return false;
        }
        // 忽略大小写、空格和标点，阻止常见的拆字/谐音绕过方式。
        String normalized = Normalizer.normalize(content, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}\\p{Z}\\s\\p{Cf}]+", "");
        return BLOCKED_TERMS.stream().anyMatch(normalized::contains);
    }
}
