package com.silverenchant.enchant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;

/** Reads data, not the HTML or JavaScript. The browser owns the presentation. */
public final class HtmlConfig {
    static final String OPEN = "<script type=\"application/json\" id=\"silver-config-v1\">";
    static final String CLOSE = "</script>";
    public static final int MAX_FILE = 128 * 1024;
    private static final int MAX_HTML = 4 * 1024 * 1024;

    private HtmlConfig() {}

    public static boolean exists(Path path) {
        return Files.exists(path, LinkOption.NOFOLLOW_LINKS);
    }

    private static final String DRAFT = "<meta name=\"silver-config-mode\" content=\"draft\">";

    /** Copy the bundled starter exactly once per missing file; never replace user data. */
    public static void extractStarter(org.bukkit.plugin.java.JavaPlugin plugin, String name) {
        Path file = plugin.getDataFolder().toPath().resolve(name);
        if (exists(file)) return;
        try (var in = plugin.getResource(name)) {
            if (in == null) throw new IOException("Starter resource missing: " + name);
            Files.copy(in, file);
            plugin.getLogger().info("Generated " + name + " editor; existing YAML stays active until an edited HTML is saved.");
        } catch (java.nio.file.FileAlreadyExistsException ignored) {
            // The administrator or another initialization path created it first.
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not generate " + name + ": " + exception.getMessage());
        }
    }

    public static boolean active(Path path) {
        if (!exists(path)) return false;
        try {
            return !source(path).contains(DRAFT);
        } catch (IOException exception) {
            return true; // report a broken active file rather than silently switch configuration
        }
    }

    public static Map<String, String> read(Path path, String project) throws IOException {
        String html = source(path);
        if (html.contains(DRAFT)) return null;
        return parse(html, project);
    }

    private static String source(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Expected a regular HTML config file");
        }
        byte[] bytes;
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            bytes = input.readNBytes(MAX_HTML + 1);
        }
        if (bytes.length > MAX_HTML) throw new IOException("HTML config exceeds 4 MiB");
        return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
    }

    private static Map<String, String> parse(String html, String project) throws IOException {
        int open = html.indexOf(OPEN);
        int end = open < 0 ? -1 : html.indexOf(CLOSE, open + OPEN.length());
        if (end < 0 || html.indexOf(OPEN, open + OPEN.length()) != -1) {
            throw new IOException("Expected one silver-config-v1 data block");
        }
        String payload = html.substring(open + OPEN.length(), end).strip();
        if (!payload.startsWith("{") || !payload.endsWith("}") || payload.indexOf('<') >= 0) {
            throw new IOException("Invalid silver-config-v1 data block");
        }
        LoaderOptions options = new LoaderOptions();
        options.setMaxAliasesForCollections(0);
        options.setNestingDepthLimit(8);
        options.setCodePointLimit(MAX_HTML);
        try {
            Map<String, Node> fields = fields(new Yaml(new SafeConstructor(options)).compose(new StringReader(payload)), 4);
            if (fields.size() != 3 || !project.equals(string(fields.get("project")))
                    || !(fields.get("version") instanceof ScalarNode version)
                    || !Tag.INT.equals(version.getTag()) || !"1".equals(version.getValue())) {
                throw new IOException("Wrong plugin or unsupported HTML config version");
            }
            Map<String, String> configs = new LinkedHashMap<>();
            for (var entry : fields(fields.get("files"), 256).entrySet()) {
                String name = entry.getKey();
                if (!name.matches("[a-z0-9_-]{1,48}\\.yml")) throw new IOException("Invalid config filename");
                String content = string(entry.getValue());
                if (content.isBlank() || content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE) {
                    throw new IOException("Invalid size for " + name);
                }
                configs.put(name, content);
            }
            if (configs.isEmpty()) throw new IOException("HTML config contains no settings");
            return configs;
        } catch (RuntimeException exception) {
            throw new IOException("Malformed silver-config-v1 data");
        }
    }

    private static Map<String, Node> fields(Node node, int limit) throws IOException {
        if (!(node instanceof MappingNode mapping) || !Tag.MAP.equals(mapping.getTag())
                || mapping.getValue().size() > limit) {
            throw new IOException("Invalid HTML config mapping");
        }
        Map<String, Node> values = new LinkedHashMap<>();
        for (var entry : mapping.getValue()) {
            if (values.putIfAbsent(string(entry.getKeyNode()), entry.getValueNode()) != null) {
                throw new IOException("Duplicate HTML config key");
            }
        }
        return values;
    }

    private static String string(Node node) throws IOException {
        if (node instanceof ScalarNode value && Tag.STR.equals(value.getTag())
                && value.getScalarStyle() == org.yaml.snakeyaml.DumperOptions.ScalarStyle.DOUBLE_QUOTED) {
            return value.getValue();
        }
        throw new IOException("Expected a quoted string in the HTML config");
    }
}
