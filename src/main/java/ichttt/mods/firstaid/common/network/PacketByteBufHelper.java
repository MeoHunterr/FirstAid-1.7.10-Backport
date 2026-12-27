package ichttt.mods.firstaid.common.network;

import java.nio.charset.StandardCharsets;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

final class PacketByteBufHelper {

    private PacketByteBufHelper() {}

    static boolean hasReadableTag(ByteBuf buf) {
        if (buf == null || buf.readableBytes() < 2) {
            return false;
        }
        short tagLen = buf.getShort(buf.readerIndex());
        return tagLen < 0 || buf.readableBytes() >= 2 + tagLen;
    }

    @Nullable
    static NBTTagCompound readTagSafe(ByteBuf buf) {
        if (!hasReadableTag(buf)) {
            return null;
        }
        try {
            return ByteBufUtils.readTag(buf);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    static String readUtf8Safe(ByteBuf buf, int maxBytes) {
        if (buf == null || !buf.isReadable()) {
            return null;
        }
        byte b0 = buf.readByte();
        int len = b0 & 127;
        if ((b0 & 128) != 0) {
            if (!buf.isReadable()) {
                return null;
            }
            byte b1 = buf.readByte();
            if ((b1 & 128) != 0) {
                return null;
            }
            len |= (b1 & 127) << 7;
        }
        if (len < 0 || len > maxBytes || buf.readableBytes() < len) {
            return null;
        }
        String str = buf.toString(buf.readerIndex(), len, StandardCharsets.UTF_8);
        buf.readerIndex(buf.readerIndex() + len);
        return str;
    }
}
