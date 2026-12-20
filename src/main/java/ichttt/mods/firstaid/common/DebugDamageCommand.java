package ichttt.mods.firstaid.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageReceiveDamage;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class DebugDamageCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "damagePlayerPart";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        if (sender instanceof EntityPlayer) {
            return "/damagePlayerPart <part> <damage> [debuff]";
        }
        return "Only usable by players";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayer)) {
            throw new CommandException(getCommandUsage(sender));
        }
        if (args.length != 2 && args.length != 3) {
            throw new CommandException("Missing arguments. Usage: " + getCommandUsage(sender));
        }
        try {
            EnumPlayerPart part = EnumPlayerPart.valueOf(args[0].toUpperCase(Locale.ENGLISH));
            float damage = Float.parseFloat(args[1]);
            boolean debuff = true;
            if (args.length == 3) {
                debuff = Boolean.parseBoolean(args[2]);
            }
            EntityPlayer player = (EntityPlayer) sender;
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel == null) {
                throw new CommandException("Unable to resolve damage model for player");
            }
            damageModel.getFromEnum(part)
                .damage(damage, player, debuff);
            if (player instanceof EntityPlayerMP && FirstAid.NETWORKING != null) {
                FirstAid.NETWORKING.sendTo(new MessageReceiveDamage(part, damage, 0F), (EntityPlayerMP) player);
            }
            if (damageModel.isDead(player)) {
                player.addChatMessage(new ChatComponentTranslation("death.attack.generic", player.func_145748_c_()));
                CommonUtils.killPlayer(player, null);
            }
        } catch (RuntimeException e) {
            throw new CommandException(e.toString());
        }
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayer)) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            EnumPlayerPart[] parts = EnumPlayerPart.VALUES;
            List<String> values = new ArrayList<String>(parts.length);
            for (EnumPlayerPart part : parts) {
                values.add(part.toString());
            }
            return getListOfStringsFromIterableMatchingLastWord(args, values);
        } else if (args.length == 3) {
            return getListOfStringsMatchingLastWord(args, "true", "false");
        }
        return Collections.emptyList();
    }
}
