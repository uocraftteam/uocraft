package com.github.uocraftteam.uocraft.computer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The players that a server knows, which are the ones who used a computer of its network, and their mail. */
public final class Mailboxes {
    public static final int MAX_ACCOUNTS = 64;
    public static final int MAX_MAILS = 32;

    public record Mail(String from, String date, String text) {
        static final Codec<Mail> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("from").forGetter(Mail::from),
                Codec.STRING.fieldOf("date").forGetter(Mail::date),
                Codec.STRING.fieldOf("text").forGetter(Mail::text)
        ).apply(instance, Mail::new));
    }

    public record Account(UUID id, String name, List<Mail> mail) {
        public static final Codec<Account> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Account::id),
                Codec.STRING.fieldOf("name").forGetter(Account::name),
                Mail.CODEC.listOf().fieldOf("mail").forGetter(Account::mail)
        ).apply(instance, (id, name, mail) -> new Account(id, name, new ArrayList<>(mail))));
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final Runnable onChange;

    public Mailboxes(Runnable onChange) {
        this.onChange = onChange;
    }

    public Collection<Account> accounts() {
        return Collections.unmodifiableCollection(accounts.values());
    }

    public void load(Iterable<Account> saved) {
        accounts.clear();
        saved.forEach(account -> accounts.put(account.id(), account));
    }

    /** Opens an account for a player, or updates the name of theirs. */
    public void join(User user) {
        if (user.id() == null) {
            return;
        }
        Account old = accounts.get(user.id());
        if (old != null && old.name().equals(user.name())) {
            return;
        }
        if (old == null && accounts.size() >= MAX_ACCOUNTS) {
            // The oldest one without mail makes room
            UUID unused = accounts.values().stream().filter(account -> account.mail().isEmpty())
                    .map(Account::id).findFirst().orElse(null);
            if (unused == null) {
                return;
            }
            accounts.remove(unused);
        }
        accounts.put(user.id(), new Account(user.id(), user.name(), old == null ? new ArrayList<>() : old.mail()));
        onChange.run();
    }

    public Optional<Account> find(String name) {
        return accounts.values().stream().filter(account -> account.name().equalsIgnoreCase(name)).findFirst();
    }

    public List<Mail> mail(User user) {
        Account account = accounts.get(user.id());
        return account == null ? List.of() : List.copyOf(account.mail());
    }

    public void clear(User user) {
        Account account = accounts.get(user.id());
        if (account != null && !account.mail().isEmpty()) {
            account.mail().clear();
            onChange.run();
        }
    }

    /** @return false if the mailbox is full */
    boolean deliver(Account account, Mail mail) {
        if (account.mail().size() >= MAX_MAILS) {
            return false;
        }
        account.mail().add(mail);
        onChange.run();
        return true;
    }
}
