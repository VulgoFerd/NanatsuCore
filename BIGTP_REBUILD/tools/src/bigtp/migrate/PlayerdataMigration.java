package bigtp.migrate;

import bigtp.core.Tag;
import bigtp.core.TpStore;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Migra cópias de playerdata (.dat, NBT comprimido com gzip) da representação anterior do BigTP
 * ({@code jrmcTplong}) para a atual ({@code jrmcTpL}), executando o {@link TpStore} real.
 *
 * <p>Regras de segurança:
 * <ul>
 *   <li>modo dry-run por padrão: nada é escrito sem {@code --apply};</li>
 *   <li>nunca escreve sobre o arquivo de origem: {@code --out} é obrigatório e precisa ser um
 *       diretório diferente de {@code --in};</li>
 *   <li>o arquivo só é gravado se todas as outras chaves sobreviverem idênticas ao round-trip.</li>
 * </ul>
 *
 * <p>Uso:
 * <pre>
 *   java -cp "build/tool-classes;build/classes" bigtp.migrate.PlayerdataMigration \
 *        --in &lt;dir&gt; [--out &lt;dir&gt; --apply] [--report &lt;arquivo&gt;]
 * </pre>
 */
public final class PlayerdataMigration {

    private static final String PERSISTED = "PlayerPersisted";
    private static final String[] TP_KEYS = {
        TpStore.KEY_AUTHORITY, TpStore.KEY_LEGACY_LONG, TpStore.KEY_MIRROR, TpStore.KEY_ANCIENT
    };

    // ------------------------------------------------------------------ NBT model

    static final class Node {
        final byte type;
        final Object value;

        Node(byte type, Object value) {
            this.type = type;
            this.value = value;
        }

        @SuppressWarnings("unchecked")
        Map<String, Node> asCompound() {
            return (Map<String, Node>) value;
        }
    }

    private static Node readPayload(DataInputStream in, byte type) throws IOException {
        switch (type) {
            case 1:
                return new Node(type, in.readByte());
            case 2:
                return new Node(type, in.readShort());
            case 3:
                return new Node(type, in.readInt());
            case 4:
                return new Node(type, in.readLong());
            case 5:
                return new Node(type, in.readFloat());
            case 6:
                return new Node(type, in.readDouble());
            case 7: {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                return new Node(type, bytes);
            }
            case 8:
                return new Node(type, in.readUTF());
            case 9: {
                byte elementType = in.readByte();
                int length = in.readInt();
                List<Node> list = new ArrayList<Node>(length);
                for (int i = 0; i < length; i++) {
                    list.add(readPayload(in, elementType));
                }
                return new Node(type, list);
            }
            case 10: {
                Map<String, Node> compound = new LinkedHashMap<String, Node>();
                while (true) {
                    byte childType = in.readByte();
                    if (childType == 0) {
                        break;
                    }
                    String name = in.readUTF();
                    compound.put(name, readPayload(in, childType));
                }
                return new Node(type, compound);
            }
            case 11: {
                int[] ints = new int[in.readInt()];
                for (int i = 0; i < ints.length; i++) {
                    ints[i] = in.readInt();
                }
                return new Node(type, ints);
            }
            case 12: {
                long[] longs = new long[in.readInt()];
                for (int i = 0; i < longs.length; i++) {
                    longs[i] = in.readLong();
                }
                return new Node(type, longs);
            }
            default:
                throw new IOException("unsupported NBT type " + type);
        }
    }

    private static void writePayload(DataOutputStream out, Node node) throws IOException {
        switch (node.type) {
            case 1:
                out.writeByte((Byte) node.value);
                break;
            case 2:
                out.writeShort((Short) node.value);
                break;
            case 3:
                out.writeInt((Integer) node.value);
                break;
            case 4:
                out.writeLong((Long) node.value);
                break;
            case 5:
                out.writeFloat((Float) node.value);
                break;
            case 6:
                out.writeDouble((Double) node.value);
                break;
            case 7: {
                byte[] bytes = (byte[]) node.value;
                out.writeInt(bytes.length);
                out.write(bytes);
                break;
            }
            case 8:
                out.writeUTF((String) node.value);
                break;
            case 9: {
                List<?> list = (List<?>) node.value;
                byte elementType = list.isEmpty() ? 0 : ((Node) list.get(0)).type;
                out.writeByte(elementType);
                out.writeInt(list.size());
                for (Object element : list) {
                    writePayload(out, (Node) element);
                }
                break;
            }
            case 10: {
                Map<String, Node> compound = node.asCompound();
                for (Map.Entry<String, Node> entry : compound.entrySet()) {
                    out.writeByte(entry.getValue().type);
                    out.writeUTF(entry.getKey());
                    writePayload(out, entry.getValue());
                }
                out.writeByte(0);
                break;
            }
            case 11: {
                int[] ints = (int[]) node.value;
                out.writeInt(ints.length);
                for (int v : ints) {
                    out.writeInt(v);
                }
                break;
            }
            case 12: {
                long[] longs = (long[]) node.value;
                out.writeInt(longs.length);
                for (long v : longs) {
                    out.writeLong(v);
                }
                break;
            }
            default:
                throw new IOException("unsupported NBT type " + node.type);
        }
    }

    static Node readFile(File file) throws IOException {
        InputStream raw = new FileInputStream(file);
        try {
            DataInputStream in = new DataInputStream(new GZIPInputStream(raw));
            byte rootType = in.readByte();
            in.readUTF(); // root name is always empty for player data
            return readPayload(in, rootType);
        } finally {
            raw.close();
        }
    }

    static void writeFile(File file, Node root) throws IOException {
        FileOutputStream raw = new FileOutputStream(file);
        DataOutputStream out = null;
        try {
            out = new DataOutputStream(new GZIPOutputStream(raw));
            out.writeByte(root.type);
            out.writeUTF("");
            writePayload(out, root);
            // Closing the wrapper finalises the gzip trailer; flushing alone truncates the file.
            out.flush();
        } finally {
            if (out != null) {
                out.close();
            } else {
                raw.close();
            }
        }
    }

    /** {@link Tag} view over the compound that holds the player's statistics. */
    static final class CompoundTag implements Tag {
        private final Map<String, Node> compound;

        CompoundTag(Map<String, Node> compound) {
            this.compound = compound;
        }

        @Override
        public boolean has(String key) {
            return compound.containsKey(key);
        }

        @Override
        public byte type(String key) {
            Node node = compound.get(key);
            return node == null ? TYPE_ABSENT : node.type;
        }

        @Override
        public int getInt(String key) {
            Node node = compound.get(key);
            return node != null && node.type == TYPE_INT ? (Integer) node.value : 0;
        }

        @Override
        public long getLong(String key) {
            Node node = compound.get(key);
            return node != null && node.type == TYPE_LONG ? (Long) node.value : 0L;
        }

        @Override
        public short getShort(String key) {
            Node node = compound.get(key);
            return node != null && node.type == TYPE_SHORT ? (Short) node.value : 0;
        }

        @Override
        public void setInt(String key, int value) {
            compound.put(key, new Node(TYPE_INT, value));
        }

        @Override
        public void setLong(String key, long value) {
            compound.put(key, new Node(TYPE_LONG, value));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Map<String, Node> findPersisted(Node root) {
        Map<String, Node> top = root.asCompound();
        Node forge = top.get("ForgeData");
        if (forge != null && forge.type == 10) {
            Node persisted = forge.asCompound().get(PERSISTED);
            if (persisted != null && persisted.type == 10) {
                return persisted.asCompound();
            }
        }
        // Fallback for layouts that are not Forge-shaped.
        if (top.containsKey(TpStore.KEY_MIRROR) || top.containsKey(TpStore.KEY_LEGACY_LONG)) {
            return top;
        }
        return null;
    }

    /** Canonical dump used to prove that no non-TP key changed. */
    private static void canonical(Node node, StringBuilder out) {
        switch (node.type) {
            case 7:
                out.append("B").append(Arrays.toString((byte[]) node.value));
                break;
            case 9:
                out.append("[");
                for (Object element : (List<?>) node.value) {
                    canonical((Node) element, out);
                }
                out.append("]");
                break;
            case 10:
                out.append("{");
                // Sorted so that key insertion order (new TP keys are appended) cannot look
                // like a change of the non-TP payload.
                for (Map.Entry<String, Node> entry : new java.util.TreeMap<String, Node>(
                        node.asCompound()).entrySet()) {
                    if (!Arrays.asList(TP_KEYS).contains(entry.getKey())) {
                        out.append(entry.getKey()).append("=");
                        canonical(entry.getValue(), out);
                        out.append(";");
                    }
                }
                out.append("}");
                break;
            case 11:
                out.append(Arrays.toString((int[]) node.value));
                break;
            case 12:
                out.append(Arrays.toString((long[]) node.value));
                break;
            default:
                out.append(node.value);
        }
    }

    private static String typeName(byte type) {
        switch (type) {
            case 0: return "absent";
            case 1: return "TAG_Byte";
            case 2: return "TAG_Short";
            case 3: return "TAG_Int";
            case 4: return "TAG_Long";
            case 5: return "TAG_Float";
            case 6: return "TAG_Double";
            case 7: return "TAG_ByteArray";
            case 8: return "TAG_String";
            case 9: return "TAG_List";
            case 10: return "TAG_Compound";
            case 11: return "TAG_IntArray";
            case 12: return "TAG_LongArray";
            default: return "unknown(" + type + ")";
        }
    }

    // ------------------------------------------------------------------ main

    public static void main(String[] args) throws Exception {
        File inDir = null;
        File outDir = null;
        File report = null;
        boolean apply = false;

        for (int i = 0; i < args.length; i++) {
            if ("--in".equals(args[i])) {
                inDir = new File(args[++i]);
            } else if ("--out".equals(args[i])) {
                outDir = new File(args[++i]);
            } else if ("--report".equals(args[i])) {
                report = new File(args[++i]);
            } else if ("--apply".equals(args[i])) {
                apply = true;
            } else {
                System.err.println("unknown argument: " + args[i]);
                System.exit(2);
            }
        }

        if (inDir == null || !inDir.isDirectory()) {
            System.err.println("usage: --in <dir> [--out <dir> --apply] [--report <file>]");
            System.exit(2);
        }
        if (apply) {
            if (outDir == null) {
                System.err.println("--apply requires --out (sources are never overwritten)");
                System.exit(2);
            }
            String in = inDir.getCanonicalPath();
            String out = outDir.getCanonicalPath();
            if (in.equals(out)) {
                System.err.println("refusing to write over the input directory: " + out);
                System.exit(2);
            }
            if (!outDir.isDirectory() && !outDir.mkdirs()) {
                System.err.println("cannot create output directory: " + outDir);
                System.exit(2);
            }
        }

        StringBuilder text = new StringBuilder();
        text.append("BIGTP B1 — migracao de playerdata\n");
        text.append("modo: ").append(apply ? "APPLY" : "DRY-RUN").append('\n');
        text.append("entrada: ").append(inDir.getCanonicalPath()).append('\n');
        if (apply) {
            text.append("saida:   ").append(outDir.getCanonicalPath()).append('\n');
        }
        text.append('\n');

        File[] files = inDir.listFiles();
        Arrays.sort(files == null ? new File[0] : files);

        int total = 0;
        int migrated = 0;
        int changed = 0;
        int skipped = 0;
        int failures = 0;

        for (File file : files) {
            if (!file.isFile() || !file.getName().endsWith(".dat")) {
                continue;
            }
            total++;
            String uuid = file.getName().substring(0, file.getName().length() - 4);
            text.append("arquivo: ").append(file.getName()).append('\n');
            text.append("  uuid: ").append(uuid).append('\n');

            Node root;
            try {
                root = readFile(file);
            } catch (IOException e) {
                failures++;
                text.append("  FALHA ao ler: ").append(e).append('\n');
                continue;
            }

            Map<String, Node> persisted = findPersisted(root);
            if (persisted == null) {
                skipped++;
                text.append("  sem ForgeData/PlayerPersisted; ignorado\n");
                continue;
            }

            boolean hasLegacyLong = persisted.containsKey(TpStore.KEY_LEGACY_LONG)
                    && persisted.get(TpStore.KEY_LEGACY_LONG).type == Tag.TYPE_LONG;
            long before = hasLegacyLong
                    ? (Long) persisted.get(TpStore.KEY_LEGACY_LONG).value
                    : (persisted.containsKey(TpStore.KEY_MIRROR)
                        && persisted.get(TpStore.KEY_MIRROR).type == Tag.TYPE_INT
                        ? (Integer) persisted.get(TpStore.KEY_MIRROR).value : 0L);

            for (String key : TP_KEYS) {
                Node node = persisted.get(key);
                text.append("  chave ").append(key).append(": ")
                        .append(typeName(node == null ? Tag.TYPE_ABSENT : node.type))
                        .append(node == null ? "" : " = " + node.value)
                        .append('\n');
            }

            boolean migratedNow = !persisted.containsKey(TpStore.KEY_AUTHORITY)
                    || persisted.get(TpStore.KEY_AUTHORITY).type != Tag.TYPE_LONG;
            String beforeCanonical = canonicalOf(root);
            CompoundTag tag = new CompoundTag(persisted);
            long after = TpStore.read(tag);
            String afterCanonical = canonicalOf(root);
            if (migratedNow) {
                migrated++;
            }
            if (before != after) {
                changed++;
            }

            text.append("  valor anterior: ").append(before).append('\n');
            text.append("  valor migrado:  ").append(after).append('\n');
            text.append("  jrmcTpL:        ").append(tag.getLong(TpStore.KEY_AUTHORITY)).append('\n');
            text.append("  espelho int:    ").append(tag.getInt(TpStore.KEY_MIRROR)).append('\n');
            text.append("  jrmcTplong:     ").append(tag.getLong(TpStore.KEY_LEGACY_LONG)).append('\n');
            text.append("  migracao nova:  ").append(migratedNow).append('\n');
            text.append("  divergencia:    ").append(before != after).append('\n');
            text.append("  outras chaves intactas: ").append(beforeCanonical.equals(afterCanonical))
                    .append('\n');

            if (!beforeCanonical.equals(afterCanonical)) {
                failures++;
                text.append("  FALHA: chaves nao-TP foram alteradas; arquivo nao sera gravado\n");
                text.append("  diff: ").append(firstDifference(beforeCanonical, afterCanonical))
                        .append('\n');
                continue;
            }

            if (!apply) {
                text.append("  (dry-run: nada gravado)\n\n");
                continue;
            }

            File target = new File(outDir, file.getName());
            writeFile(target, root);
            Node reread = readFile(target);
            Map<String, Node> rereadPersisted = findPersisted(reread);
            long rereadValue = new CompoundTag(rereadPersisted).getLong(TpStore.KEY_AUTHORITY);
            boolean ok = rereadValue == after
                    && canonicalOf(reread).equals(afterCanonical);
            text.append("  gravado em:     ").append(target.getPath()).append('\n');
            text.append("  releitura:      ").append(rereadValue)
                    .append(ok ? " (OK)" : " (DIVERGENTE)").append('\n');
            if (!ok) {
                failures++;
            }
            text.append('\n');
        }

        text.append("resumo: arquivos=").append(total)
                .append(" migrados=").append(migrated)
                .append(" valor_alterado=").append(changed)
                .append(" ignorados=").append(skipped)
                .append(" falhas=").append(failures).append('\n');

        if (report != null) {
            FileOutputStream stream = new FileOutputStream(report);
            try {
                stream.write(text.toString().getBytes("UTF-8"));
            } finally {
                stream.close();
            }
            System.out.println("relatorio: " + report.getPath());
        }
        System.out.print(text.toString());

        if (failures > 0) {
            System.exit(1);
        }
    }

    /** Short context window around the first difference, for the report. */
    private static String firstDifference(String before, String after) {
        int limit = Math.min(before.length(), after.length());
        int i = 0;
        while (i < limit && before.charAt(i) == after.charAt(i)) {
            i++;
        }
        int from = Math.max(0, i - 60);
        int toBefore = Math.min(before.length(), i + 60);
        int toAfter = Math.min(after.length(), i + 60);
        return "em " + i + " antes=\"" + before.substring(from, toBefore)
                + "\" depois=\"" + after.substring(from, toAfter) + "\"";
    }

    private static String canonicalOf(Node root) {
        StringBuilder builder = new StringBuilder();
        canonical(root, builder);
        return builder.toString();
    }

}
