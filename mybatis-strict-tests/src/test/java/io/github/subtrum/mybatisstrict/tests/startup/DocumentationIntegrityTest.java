package io.github.subtrum.mybatisstrict.tests.startup;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Prevents documentation and AI-guide drift by verifying that every referenced SDK class exists on
 * the classpath, no obsolete pre-rename symbols remain, and {@code docs/error-codes.md} stays 100%
 * synchronized with {@link StrictErrorCode}.
 */
public class DocumentationIntegrityTest {
    private static final Pattern SDK_CLASS_REFERENCE =
            Pattern.compile("io\\.github\\.subtrum\\.mybatisstrict(?:\\.[a-z0-9_]+)*\\.[A-Z][A-Za-z0-9_]*");
    private static final Pattern ERROR_CODE_FORMAT = Pattern.compile("^MS-([BSQR])-(\\d{4})$");
    private static final Pattern ERROR_CODE_TABLE_ROW = Pattern.compile(
            "^\\|\\s*`(MS-[BSQR]-\\d{4})`\\s*\\|\\s*`([BSQR])`\\s*\\|\\s*`(ERROR|WARN)`\\s*\\|\\s*`([^`]+)`\\s*\\|\\s*`([^`]+)`\\s*\\|\\s*`([^`]+)`\\s*\\|\\s*(.+)\\s*\\|$");

    @Test
    void allMarkdownAndAiGuidesReferenceRealClassesAndAvoidObsoleteSymbols() throws IOException {
        Path root = locateRepoRoot();
        List<Path> docFiles = collectDocumentationFiles(root);
        assertFalse(docFiles.isEmpty(), "Expected documentation files in repository");

        for (Path file : docFiles) {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            assertNoObsoleteSymbols(root.relativize(file), content);
            assertReferencedSdkClassesExist(root.relativize(file), content);
        }

        try (Stream<Path> docsStream = Files.list(root.resolve("docs"))) {
            List<Path> reviewArtifacts = docsStream
                    .filter(p -> p.getFileName().toString().startsWith("review-"))
                    .toList();
            assertTrue(
                    reviewArtifacts.isEmpty(),
                    "Obsolete review artifacts should not remain in docs/: " + reviewArtifacts);
        }
    }

    @Test
    void errorCodeCatalogMatchesDocumentationBidirectionally() throws IOException {
        Path root = locateRepoRoot();
        Path errorCodesDoc = root.resolve("docs/error-codes.md");
        assertTrue(Files.exists(errorCodesDoc), "Missing docs/error-codes.md");

        Map<String, List<String>> documented = new LinkedHashMap<>();
        for (String line : Files.readAllLines(errorCodesDoc, StandardCharsets.UTF_8)) {
            Matcher row = ERROR_CODE_TABLE_ROW.matcher(line.trim());
            if (!row.matches()) {
                continue;
            }
            String code = row.group(1);
            assertFalse(documented.containsKey(code), "Duplicate error code row in docs/error-codes.md: " + code);
            documented.put(code, List.of(row.group(2), row.group(3), row.group(4), row.group(5), row.group(6)));
        }

        Map<String, StrictErrorCode> declared = new LinkedHashMap<>();
        for (StrictErrorCode entry : StrictErrorCode.values()) {
            String code = entry.getCode();
            Matcher format = ERROR_CODE_FORMAT.matcher(code);
            assertTrue(format.matches(), "Invalid error code format: " + code);
            assertEquals(entry.getStage().getSymbol(), format.group(1), "Stage mismatch for " + code);
            int number = Integer.parseInt(format.group(2));
            if (entry.getLevel() == StrictErrorCode.Level.ERROR) {
                assertTrue(number >= 1 && number <= 8999, "ERROR code must be 0001..8999: " + code);
            } else {
                assertTrue(number >= 9001 && number <= 9999, "WARN code must be 9001..9999: " + code);
            }
            assertFalse(declared.containsKey(code), "Duplicate enum error code: " + code);
            declared.put(code, entry);

            List<String> docRow = documented.get(code);
            assertNotNull(docRow, "Error code missing from docs/error-codes.md: " + code);
            assertEquals(entry.getStage().getSymbol(), docRow.get(0), "Stage mismatch in doc for " + code);
            assertEquals(entry.getLevel().name(), docRow.get(1), "Level mismatch in doc for " + code);
            assertEquals(entry.getSince(), docRow.get(2), "since mismatch in doc for " + code);
            assertEquals(entry.getRemovedIn(), docRow.get(3), "removedIn mismatch in doc for " + code);
            assertEquals(entry.getTemplate(), docRow.get(4), "template mismatch in doc for " + code);
        }

        for (String docCode : documented.keySet()) {
            assertTrue(declared.containsKey(docCode), "Documented code missing from StrictErrorCode: " + docCode);
        }
    }

    private static Path locateRepoRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("AGENTS.md")) && Files.isDirectory(current.resolve("docs"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository root");
    }

    private static List<Path> collectDocumentationFiles(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String name : List.of(
                "README.md",
                "README.zh-CN.md",
                "AGENTS.md",
                "CONTRIBUTING.md",
                "CHANGELOG.md",
                "SECURITY.md",
                "llms.txt",
                "skills/mybatis-strict/SKILL.md")) {
            Path candidate = root.resolve(name);
            if (Files.exists(candidate)) {
                files.add(candidate);
            }
        }
        try (Stream<Path> docs = Files.walk(root.resolve("docs"))) {
            docs.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".md"))
                    .forEach(files::add);
        }
        return files;
    }

    private static void assertNoObsoleteSymbols(Path relativePath, String content) {
        for (String obsolete : List.of(
                "mybatis.strict.", "StrictRuntime", "@PartitionKey", "RowKey", "allMax2000", "ModelSelectBuilder")) {
            assertFalse(content.contains(obsolete), "Obsolete symbol '" + obsolete + "' found in " + relativePath);
        }
    }

    private static void assertReferencedSdkClassesExist(Path relativePath, String content) {
        Matcher matcher = SDK_CLASS_REFERENCE.matcher(content);
        while (matcher.find()) {
            String className = matcher.group();
            assertDoesNotThrow(
                    () -> Class.forName(className, false, DocumentationIntegrityTest.class.getClassLoader()),
                    "Broken SDK class reference '" + className + "' in " + relativePath);
        }
    }
}
