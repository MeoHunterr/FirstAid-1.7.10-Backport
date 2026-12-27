package ichttt.mods.firstaid.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.DirectDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.network.MessageSyncDamageModel;

public class DebugDamageCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "damagePlayerPart";
    }

    @Override
    public List<String> getCommandAliases() {
        return Collections.singletonList("damagePart");
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/damagePlayerPart <part|ALL> <damage> [debuff]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length < 2 || args.length > 3) {
            throw new WrongUsageException(getCommandUsage(sender));
        }

        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
        if (damageModel == null) {
            throw new CommandException("Player has no FirstAid damage model.");
        }

        boolean applyAll = "ALL".equalsIgnoreCase(args[0]);
        EnumPlayerPart singlePart = null;
        if (!applyAll) {
            try {
                singlePart = EnumPlayerPart.valueOf(args[0].toUpperCase(Locale.ENGLISH));
            } catch (IllegalArgumentException e) {
                throw new WrongUsageException("Unknown part: " + args[0]);
            }
        }

        float damage;
        try {
            damage = Float.parseFloat(args[1]);
        } catch (NumberFormatException e) {
            throw new WrongUsageException("Invalid damage number: " + args[1]);
        }
        if (Float.isNaN(damage) || Float.isInfinite(damage)) {
            throw new WrongUsageException("Damage must be a finite number");
        }
        if (damage == 0F) {
            return;
        }

        boolean debuff = true;
        if (args.length >= 3) {
            debuff = parseBoolean(sender, args[2]);
        }

        EnumPlayerPart[] targets = applyAll ? EnumPlayerPart.VALUES : new EnumPlayerPart[] { singlePart };
        for (EnumPlayerPart part : targets) {
            if (damage > 0F) {
                DamageDistribution.handleDamageTaken(
                    new DirectDamageDistribution(part, debuff),
                    damageModel,
                    damage,
                    player,
                    DamageSource.outOfWorld,
                    false,
                    false,
                    true);
            } else {
                AbstractDamageablePart damageablePart = damageModel.getFromEnum(part);
                damageablePart.heal(-damage, player, debuff);
            }
        }

        if (player.playerNetServerHandler != null) {
            FirstAid.NETWORKING.sendTo(new MessageSyncDamageModel(damageModel, false), player);
        }
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<String>(EnumPlayerPart.VALUES.length + 1);
            options.add("ALL");
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                options.add(part.name());
            }
            return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
        }
        if (args.length == 3) {
            return getListOfStringsMatchingLastWord(args, new String[] { "true", "false" });
        }
        return null;
    }
}
