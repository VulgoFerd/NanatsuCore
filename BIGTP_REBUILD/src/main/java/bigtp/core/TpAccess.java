package bigtp.core;

import JinRyuu.JRMCore.JRMCoreH;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;

/**
 * Bytecode-facing facade.
 *
 * <p>Every method here is referenced directly from patched JRMCore bytecode, so the names and
 * descriptors in this class are part of the patch contract and must not be renamed without
 * updating {@code TpPatcher}.
 *
 * <p>Threading: the tag methods are pure with respect to the supplied tag. Minecraft calls them
 * from the server thread; the per-player resync bookkeeping is shared but keyed by
 * {@link UUID} and only touched from that thread.
 */
public final class TpAccess {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Prefix of the legacy compound that stores player statistics. */
    public static final String PLAYER_COMPOUND = "pres";

    /**
     * Per-player resync bookkeeping.
     *
     * <p>Keyed by {@link UUID} on purpose. Keying by {@code EntityPlayer} kept a strong
     * reference to every player that ever logged in: the maps grew for the whole uptime of the
     * server and no player could be garbage collected after logout. Entries are also settled
     * after {@link #STALE_MILLIS} without a tick, so a login that never comes back cannot
     * accumulate forever. JRMCore has no logout event handler to hook, so expiry is the only
     * cleanup that does not depend on patching a class that does not exist.
     */
    private static final class State {
        int syncCalls;
        int probeTicks;
        boolean probeDone;
        boolean pendingSync;
        long lastSeen;
    }

    /** Entries that stopped ticking (player left) are settled after 10 minutes. */
    private static final long STALE_MILLIS = 10L * 60L * 1000L;

    /** Periodic calls between two sweeps of stale entries. */
    private static final int SWEEP_EVERY = 512;

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<UUID, State>();

    /** Periodic calls seen since the last sweep; server thread only. */
    private static int sweeps;

    /** Bookkeeping of one player, created on first use. */
    private static State state(UUID id) {
        State current = STATES.get(id);
        if (current != null) {
            return current;
        }
        State created = new State();
        State raced = STATES.putIfAbsent(id, created);
        return raced == null ? created : raced;
    }

    /**
     * Settles the bookkeeping of players that stopped ticking.
     *
     * @return number of entries removed; used by tests and diagnostics
     */
    public static int expireStale(long now) {
        int removed = 0;
        for (Map.Entry<UUID, State> e : STATES.entrySet()) {
            if (now - e.getValue().lastSeen > STALE_MILLIS
                    && STATES.remove(e.getKey(), e.getValue())) {
                removed++;
            }
        }
        return removed;
    }

    /** Number of players with live bookkeeping; used by tests and diagnostics. */
    public static int trackedPlayers() {
        return STATES.size();
    }

    /** Drops all bookkeeping of a player (logout or disconnect). */
    public static void forget(EntityPlayer player) {
        if (player != null) {
            forget(player.func_110124_au());
        }
    }

    /** Drops all bookkeeping of one player id. */
    public static void forget(UUID id) {
        if (id != null) {
            STATES.remove(id);
        }
    }

    static {
        // The protocol version is logged once so an operator can tell from the server log which
        // wire format this build speaks, and compare it with the client build they distributed.
        debug("PROTOCOL " + Protocol.describe());
        // NBT conflicts found while reading TP are reported to bigtp-debug.log instead of
        // being silently reinterpreted.
        TpStore.setDiagnostics(new TpStore.Diagnostics() {
            @Override
            public void warn(String message) {
                debug("TPSTORE " + message);
            }
        });
    }

    private TpAccess() {
    }

    /**
     * Appends a line to the diagnostic log.
     *
     * <p>The ground truth for "did the server see the click, and with which balance?". The file
     * used to be written without limit and without rotation; {@link BigTpLog} bounds it (rotation,
     * collapsing of repeated lines, {@code -Dbigtp.log=0} to disable).
     */
    private static void debug(String message) {
        BigTpLog.write(message);
    }

    // ---------------------------------------------------------------- tag based

    /** Authoritative 64-bit balance of the supplied compound. */
    public static long read(NBTTagCompound nbt) {
        return TpStore.read(new McTag(nbt));
    }

    /** Saturated 32-bit view, used by HUDs and legacy arithmetic. */
    public static int readInt(NBTTagCompound nbt) {
        return TpStore.mirror(TpStore.read(new McTag(nbt)));
    }

    /** Saturates a 64-bit balance into the legacy 32-bit field domain. */
    public static int mirror(long value) {
        return TpStore.mirror(value);
    }

    /** Absolute write. */
    public static void set(NBTTagCompound nbt, long value) {
        TpStore.write(new McTag(nbt), value);
    }

    /** Additive gain. */
    public static void gain(NBTTagCompound nbt, long delta) {
        TpStore.gain(new McTag(nbt), delta);
    }

    /** Additive gain without the per-event cap (admin/override path). */
    public static void gainUncapped(NBTTagCompound nbt, long delta) {
        TpStore.gainUncapped(new McTag(nbt), delta);
    }

    /** Amount actually applied by the last tracked write on this thread. */
    private static final ThreadLocal<long[]> LAST_WRITE_AMOUNT = new ThreadLocal<long[]>() {
        @Override
        protected long[] initialValue() {
            return new long[1];
        }
    };

    /**
     * {@link #spend} that records how much was really removed.
     *
     * <p>The stock /jrmctp confirmation computes the reported amount from the 32-bit mirror,
     * so anything above Integer.MAX_VALUE was announced as 2147483647. The command uses this
     * variant (through bytecode) and then prints {@link #lastWriteAmount()}.
     */
    public static void spendTracked(NBTTagCompound nbt, long delta) {
        long before = read(nbt);
        // An over-spend must not touch the balance: the command's guard should have
        // already skipped this call, but defending here keeps the authority intact even
        // if a caller (or a stale client) reaches us with an impossible amount.
        if (delta <= 0L || delta > before) {
            LAST_WRITE_AMOUNT.get()[0] = 0L;
            return;
        }
        long after = TpStore.spend(new McTag(nbt), delta);
        LAST_WRITE_AMOUNT.get()[0] = Math.max(0L, before - after);
    }

    /** {@link #gainUncapped} that records how much was really added. */
    public static void gainTracked(NBTTagCompound nbt, long delta) {
        long before = read(nbt);
        long after = TpStore.gainUncapped(new McTag(nbt), delta);
        LAST_WRITE_AMOUNT.get()[0] = Math.max(0L, after - before);
    }

    /** Amount applied by the last {@link #spendTracked}/{@link #gainTracked} on this thread. */
    public static long lastWriteAmount() {
        return LAST_WRITE_AMOUNT.get()[0];
    }

    /**
     * Human-readable refusal shown when a take is larger than the balance.
     *
     * <p>Without this the guard skipped the whole command silently, which looks like a broken
     * command. The values are the exact longs the guard compared, so the player can see why the
     * operation was refused.
     */
    public static String insufficientMessage(long requested, long balance) {
        return "\u00a7cTP insuficiente: precisa de " + requested + ", saldo atual " + balance
                + ". Gasto cancelado.";
    }

    /**
     * Sends the refusal notice to whoever ran {@code /jrmctp}.
     *
     * <p>Called from the failure branch of the injected guard. The guard has already read the
     * balance before jumping here; this method reads it again only to render the message, so the
     * spend path itself stays untouched.
     */
    public static void notifyInsufficient(ICommandSender sender, long requested, long balance) {
        debug("TPREFUSE requested=" + requested + " balance=" + balance);
        if (sender != null) {
            sender.func_145747_a(new ChatComponentText(insufficientMessage(requested, balance)));
        }
    }

    /**
     * Base value that lets the patched add message report {@link #lastWriteAmount()}.
     *
     * <p>That message computes {@code amount - (base + amount - getMaxTP())}, so the base has
     * to be {@code getMaxTP() - applied} for the printed number to be the real gain.
     */
    public static long gainReportBase() {
        return (long) JRMCoreH.getMaxTP() - lastWriteAmount();
    }

    /** Subtractive cost, floored at zero. */
    public static void spend(NBTTagCompound nbt, long delta) {
        TpStore.spend(new McTag(nbt), delta);
    }

    /**
     * Replacement for {@code NBTTagCompound.func_74768_a("jrmcTpint", int)}.
     *
     * <p>Any other key is forwarded untouched, so the substitution is safe on every call site
     * that writes the TP key and harmless on the ones that do not.
     */
    public static void setCompat(NBTTagCompound nbt, String key, int newValue) {
        if (!TpStore.KEY_MIRROR.equals(key)) {
            nbt.func_74768_a(key, newValue);
            return;
        }
        long before = read(nbt);
        long after = TpStore.applyLegacyIntWrite(new McTag(nbt), newValue);
        debug("setCompat(jrmcTpint) newValue=" + newValue + " before=" + before
                + " after=" + after + " mirror=" + TpStore.mirror(after));
    }

    /**
     * Diagnostic-only: replays the {@code +1000} skill-learn packet server-side on login.
     *
     * <p>Enabled with {@code -Dbigtp.probe=1}. It calls the same {@code handleStats3(1, id, 1,
     * player)} the network handler would call, so {@code bigtp-debug.log} shows whether the learn
     * path reaches {@code setCompat} and with which 64-bit balance. Inert without the flag.
     */
    public static void probeSkillLearn(EntityPlayer player) {
        if (System.getProperty("bigtp.probe") == null) {
            return;
        }
        try {
            NBTTagCompound pres = pres(player);
            debug("PROBE login authority=" + read(pres) + " mirror=" + readInt(pres)
                    + " ssltsBefore=\"" + pres.func_74779_i("jrmcSSlts") + "\"");
            Class<?> handler = Class.forName("JinRyuu.JRMCore.JRMCorePacHanS");
            Object instance = handler.newInstance();
            java.lang.reflect.Method learn = handler.getMethod("handleStats3",
                    byte.class, byte.class, byte.class, EntityPlayer.class);
            for (int id = 0; id < 4; id++) {
                learn.invoke(instance, (byte) 1, (byte) id, (byte) 1, player);
                debug("PROBE after id=" + id + " authority=" + read(pres) + " mirror="
                        + readInt(pres) + " sslts=\"" + pres.func_74779_i("jrmcSSlts") + "\"");
            }
        } catch (Throwable t) {
            debug("PROBE failed: " + t);
        }
    }

    /**
     * Diagnostic-only: replays an attribute upgrade a few seconds after login.
     *
     * <p>Enabled with {@code -Dbigtp.attrprobe=<packetByte>}; {@code 18} means "1000 points of
     * the first attribute" (byte / 6 = mode 3, byte % 6 = attribute 0). It waits ~200
     * {@code handleTick} calls because the DBC player data (power type, attributes) is not ready
     * at {@code PlayerLoggedInEvent}. Inert without the flag.
     */
    public static void probeAttrUpgrade(EntityPlayer player) {
        String idx = System.getProperty("bigtp.attrprobe");
        if (idx == null) {
            return;
        }
        State state = state(player.func_110124_au());
        state.lastSeen = System.currentTimeMillis();
        if (state.probeDone) {
            return;
        }
        if (state.probeTicks < 200) {
            state.probeTicks++;
            return;
        }
        state.probeDone = true;
        try {
            int b = Integer.parseInt(idx.trim());
            NBTTagCompound pres = pres(player);
            debug("ATTRPROBE before balance=" + read(pres) + " ability=" + readInt(pres)
                    + " attrs=" + java.util.Arrays.toString(JRMCoreH.PlyrAttrbts(player)));
            Class<?> handler = Class.forName("JinRyuu.JRMCore.JRMCorePacHanS");
            Object instance = handler.newInstance();
            java.lang.reflect.Method upgrade = handler.getMethod("handleUpgrade",
                    byte.class, EntityPlayer.class);
            upgrade.invoke(instance, (byte) b, player);
            debug("ATTRPROBE after byte=" + b + " balance=" + read(pres)
                    + " attrs=" + java.util.Arrays.toString(JRMCoreH.PlyrAttrbts(player)));
        } catch (Throwable t) {
            debug("ATTRPROBE failed: " + t);
        }
    }

    // ------------------------------------------------------------ player based

    private static NBTTagCompound pres(EntityPlayer player) {
        return JRMCoreH.nbt(player, PLAYER_COMPOUND);
    }

    public static long readP(EntityPlayer player) {
        return read(pres(player));
    }

    public static int readIntP(EntityPlayer player) {
        return readInt(pres(player));
    }

    public static void setP(EntityPlayer player, long value) {
        set(pres(player), value);
    }

    /** Exact 64-bit cost of an attribute upgrade (mode 0..3 = 1/10/100/1000 point(s)). */
    public static long attrCstLong(int[] attrs, int mode) {
        return AttributeCost.total(attrs, mode);
    }

    /**
     * True when the 64-bit balance covers {@code cost}.
     *
     * <p>Bytecode contract: called as {@code affordUpgrade(J LEntityPlayer;)Z} with the cost on
     * the stack below the player, so the stock {@code handleUpgrade} keeps its locals intact.
     */
    public static boolean affordUpgrade(long cost, EntityPlayer player) {
        return cost > 0L && readP(player) >= cost;
    }

    /** Deducts the exact 64-bit cost of an attribute upgrade. */
    public static void spendAttrUpgrade(EntityPlayer player, int[] attrs, int mode) {
        long cost = AttributeCost.total(attrs, mode);
        if (cost > 0L) {
            long before = readP(player);
            TpStore.spend(new McTag(pres(player)), cost);
            debug("ATTR spend mode=" + mode + " cost=" + cost + " before=" + before
                    + " after=" + readP(player));
        } else {
            debug("ATTR spend mode=" + mode + " cost=0 (refused)");
        }
    }

    public static void gainP(EntityPlayer player, long delta) {
        gain(pres(player), delta);
    }

    /** Number of client-supplied TP amounts refused since JVM start (diagnostics). */
    public static long rejectedIngress() {
        return TpIngress.rejected();
    }

    /** Number of client-supplied TP amounts clamped to the per-event ceiling. */
    public static long cappedIngress() {
        return TpIngress.capped();
    }

    public static void spendP(EntityPlayer player, long delta) {
        spend(pres(player), delta);
    }

    /**
     * Replacement for {@code NBTTagCompound.func_74768_a("jrmcTpint", gain)} on additive paths.
     *
     * <p>Same descriptor as the method it replaces, so the patched instruction keeps the exact
     * stack shape of the original and no stack-map frame has to be recomputed.
     */
    public static void gainCompat(NBTTagCompound nbt, String key, int delta) {
        if (!TpStore.KEY_MIRROR.equals(key)) {
            nbt.func_74768_a(key, delta);
            return;
        }
        // This is the only TP write whose amount comes from the client (handleData). The amount
        // is validated here, before the balance changes: a non-positive value is refused and a
        // value above the original per-event ceiling (getMaxTP, 2e9) is clamped to it.
        TpIngress.Verdict verdict = TpIngress.check(delta);
        long applied = TpIngress.sanitized(delta);
        if (verdict != TpIngress.Verdict.ACCEPT) {
            debug("INGRESS " + verdict + " delta=" + delta + " applied=" + applied
                    + " balance=" + read(nbt) + " rejected_total=" + TpIngress.rejected());
        }
        if (applied <= 0L) {
            return;
        }
        TpStore.gain(new McTag(nbt), applied);
        // Accepted client-driven gains are rare (one per reward/purchase event) and are the only
        // ones an operator cannot reconstruct from the game log, so each one is recorded with the
        // resulting balance. Repeated identical lines are how a replayed packet shows up.
        if (verdict == TpIngress.Verdict.ACCEPT) {
            debug("INGRESS ACCEPT delta=" + applied + " balance=" + read(nbt));
        }
    }

    /**
     * Replacement for {@code JRMCoreH.Stats2(EntityPlayer, int, int, byte, int[])}.
     *
     * <p>Discards the legacy 32-bit argument and pushes the authoritative 64-bit balance to the
     * client instead. Same descriptor as the original, so the call site is unchanged apart from
     * its owner.
     */
    public static void Stats2Compat(EntityPlayer player, int legacyTp, int curExp, byte align,
            int[] attributes) {
        long tp = readP(player);
        debug("Stats2Compat tp=" + tp + " mirror=" + TpStore.mirror(tp));
        JRMCoreH.Stats2L(player, tp, curExp, align, attributes);
    }

    /**
     * Pushes the player's current 64-bit TP (and stats) to the client. Used on login/respawn so
     * the HUD is not stuck at zero until the next periodic sync or command.
     */
    public static void syncClient(EntityPlayer player) {
        NBTTagCompound pres = pres(player);
        int curExp = pres.func_74771_c("jrmcExp");
        byte align = pres.func_74771_c("jrmcAlign");
        int[] attrs = JRMCoreH.PlyrAttrbts(player);
        JRMCoreH.Stats2L(player, read(pres), curExp, align, attrs);
    }

    /**
     * Push fired once per {@code handleStats3} call, i.e. after a skill learn or level-up.
     *
     * <p>Logged as {@code SKILLSYNC} so a purchase can be traced in {@code bigtp-debug.log}: the
     * shim write ({@code setCompat}) is followed by this line carrying the resulting balance.
     */
    public static void syncAfterSkill(EntityPlayer player) {
        debug("SKILLSYNC tp=" + readP(player));
        syncClient(player);
    }

    /**
     * Push fired after a TP debit outside the skill packet (techniques, quad packets, the racial
     * skill command, the TP command).
     *
     * <p>Logged as {@code SPENDSYNC site=<label>} so the debit can be traced in
     * {@code bigtp-debug.log} next to the {@code setCompat} line it follows.
     */
    public static void syncAfterSpend(EntityPlayer player, String site) {
        debug("SPENDSYNC site=" + site + " tp=" + readP(player));
        syncClient(player);
    }

    /** Marks a player for a one-shot 64-bit TP push on the next handleTick. */
    public static void flagForSync(EntityPlayer player) {
        if (player != null) {
            flagForSync(player.func_110124_au());
        }
    }

    /** Marks a player by id for a one-shot push (only the id is known). */
    public static void flagForSync(UUID id) {
        if (id == null) {
            return;
        }
        State state = state(id);
        state.pendingSync = true;
        state.lastSeen = System.currentTimeMillis();
    }

    /** Pushes the 64-bit TP once for flagged players, then clears the flag. */
    public static void syncClientIfNeeded(EntityPlayer player) {
        if (player == null || !consumeSyncRequest(player.func_110124_au())) {
            return;
        }
        syncClient(player);
    }

    /** Consumes the pending push flag of a player id; true only once per login. */
    public static boolean consumeSyncRequest(UUID id) {
        if (id == null) {
            return false;
        }
        State state = STATES.get(id);
        if (state == null) {
            return false;
        }
        state.lastSeen = System.currentTimeMillis();
        if (!state.pendingSync) {
            return false;
        }
        state.pendingSync = false;
        return true;
    }

    /**
     * Periodic resync driven by {@code JRMCoreComTickH.updatePlayersData}.
     *
     * <p>The single login push can reach the client before its player entity and stat sheet are
     * ready, which leaves the HUD at zero and the attribute buttons dead until the player
     * relogs. Pushing again for the first ~100 calls and then periodically keeps the client in
     * sync without depending on that timing.
     */
    public static void syncClientPeriodic(EntityPlayer player) {
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        State state = state(player.func_110124_au());
        state.lastSeen = now;
        int n = state.syncCalls++;
        if (n < 3) {
            debug("SYNCPERIODIC n=" + n + " tp=" + readP(player));
        }
        if (n < 100 || n % 40 == 0) {
            syncClient(player);
        }
        // A player that leaves never ticks again, so his entry would stay forever:
        // settle the stale ones every few hundred calls instead of on logout, because
        // JRMCore ships no PlayerLoggedOutEvent handler to hook.
        if (++sweeps % SWEEP_EVERY == 0) {
            int removed = expireStale(now);
            debug("STATE tracked=" + STATES.size() + " removed=" + removed);
        }
    }

    /**
     * Replacement for {@code JRMCoreH.setInt(int, EntityPlayer, String)}.
     *
     * <p>Non-TP keys keep their original behaviour; the TP key is interpreted as a delta
     * against the saturated mirror.
     */
    public static void setCompatP(int newValue, EntityPlayer player, String key) {
        if (!TpStore.KEY_MIRROR.equals(key)) {
            JRMCoreH.setInt(newValue, player, key);
            return;
        }
        long before = readP(player);
        long after = TpStore.applyLegacyIntWrite(new McTag(pres(player)), newValue);
        debug("setCompatP(jrmcTpint) newValue=" + newValue + " before=" + before
                + " after=" + after);
    }
}
