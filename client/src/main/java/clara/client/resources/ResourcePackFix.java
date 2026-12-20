package clara.client.resources;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Fixes common 1.8.9 resource pack discovery failures:
 *  1) Double-nested extracted folders (e.g. resourcepacks/PackName/PackName/pack.mcmeta)
 *  2) Case-insensitive .ZIP extension
 *  3) .zip archives where pack.mcmeta is nested inside a single top-level directory
 */
public final class ResourcePackFix {
    private static final String CACHE_DIR_NAME = ".pluma_unpacked";

    private ResourcePackFix() {
    }

    public static List<File> expandResourcePackFiles(List<File> original, File resourcePacksDir) {
        if (resourcePacksDir == null || !resourcePacksDir.isDirectory()) {
            return original;
        }
        File[] children = resourcePacksDir.listFiles();
        if (children == null) {
            return original;
        }

        List<File> result = new ArrayList<File>();
        Set<String> seen = new HashSet<String>();
        if (original != null) {
            for (int i = 0; i < original.size(); i++) {
                File f = original.get(i);
                if (f == null) continue;
                File resolved = resolvePackCandidate(f, resourcePacksDir);
                addUnique(result, seen, resolved != null ? resolved : f);
            }
        }

        for (int i = 0; i < children.length; i++) {
            File child = children[i];
            if (child == null) continue;
            String name = child.getName();
            if (name.startsWith(".") || CACHE_DIR_NAME.equalsIgnoreCase(name)) {
                continue;
            }
            File resolved = resolvePackCandidate(child, resourcePacksDir);
            if (resolved != null) {
                addUnique(result, seen, resolved);
            }
        }
        return result;
    }

    private static File resolvePackCandidate(File candidate, File resourcePacksDir) {
        if (candidate.isDirectory()) {
            if (new File(candidate, "pack.mcmeta").isFile()) {
                return candidate;
            }
            return findNestedPackDir(candidate, 2);
        }
        if (candidate.isFile() && candidate.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return resolveZipPack(candidate, resourcePacksDir);
        }
        return null;
    }

    private static File findNestedPackDir(File dir, int maxDepth) {
        if (maxDepth <= 0 || dir == null || !dir.isDirectory()) {
            return null;
        }
        File[] subs = dir.listFiles();
        if (subs == null) {
            return null;
        }
        for (int i = 0; i < subs.length; i++) {
            File sub = subs[i];
            if (sub == null || !sub.isDirectory() || "__MACOSX".equalsIgnoreCase(sub.getName())) {
                continue;
            }
            if (new File(sub, "pack.mcmeta").isFile()) {
                return sub;
            }
            File deeper = findNestedPackDir(sub, maxDepth - 1);
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    private static File resolveZipPack(File zipFile, File resourcePacksDir) {
        ZipFile zf = null;
        try {
            zf = new ZipFile(zipFile);
            if (zf.getEntry("pack.mcmeta") != null) {
                return zipFile;
            }
            // Look for a single-level nested pack.mcmeta inside the zip (e.g. "MyPack/pack.mcmeta")
            String nestedPrefix = null;
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName().replace('\\', '/');
                if (n.startsWith("__MACOSX/")) {
                    continue;
                }
                if (n.endsWith("/pack.mcmeta")) {
                    String prefix = n.substring(0, n.length() - "pack.mcmeta".length());
                    int slashes = 0;
                    for (int i = 0; i < prefix.length(); i++) {
                        if (prefix.charAt(i) == '/') slashes++;
                    }
                    if (slashes <= 2) {
                        nestedPrefix = prefix;
                        break;
                    }
                }
            }
            if (nestedPrefix == null) {
                return zipFile;
            }

            String base = zipFile.getName();
            if (base.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                base = base.substring(0, base.length() - 4);
            }
            String safeBase = base.replaceAll("[<>:\"/\\\\|?*]", "_").trim();
            if (safeBase.isEmpty()) {
                safeBase = "pack";
            }
            File cacheRoot = new File(resourcePacksDir, CACHE_DIR_NAME);
            File targetDir = new File(cacheRoot, safeBase);
            File stamp = new File(targetDir, ".pluma_stamp");
            String expectedStamp = zipFile.length() + ":" + zipFile.lastModified();
            if (new File(targetDir, "pack.mcmeta").isFile() && stampMatches(stamp, expectedStamp)) {
                return targetDir;
            }
            if (extractNestedZip(zf, nestedPrefix, targetDir)) {
                writeStamp(stamp, expectedStamp);
                return targetDir;
            }
            return zipFile;
        } catch (Throwable ignored) {
            return zipFile;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static boolean extractNestedZip(ZipFile zf, String prefix, File targetDir) throws IOException {
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return false;
        }
        String canonTarget = targetDir.getCanonicalPath() + File.separator;
        Enumeration<? extends ZipEntry> entries = zf.entries();
        byte[] buf = new byte[8192];
        while (entries.hasMoreElements()) {
            ZipEntry e = entries.nextElement();
            String name = e.getName().replace('\\', '/');
            if (!name.startsWith(prefix)) {
                continue;
            }
            String rel = name.substring(prefix.length());
            if (rel.isEmpty() || rel.startsWith("/") || rel.contains("..")) {
                continue;
            }
            File out = new File(targetDir, rel);
            if (!out.getCanonicalPath().startsWith(canonTarget)) {
                continue;
            }
            if (e.isDirectory()) {
                out.mkdirs();
                continue;
            }
            File parent = out.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            InputStream in = zf.getInputStream(e);
            FileOutputStream fos = new FileOutputStream(out);
            try {
                int r;
                while ((r = in.read(buf)) != -1) {
                    fos.write(buf, 0, r);
                }
            } finally {
                fos.close();
                in.close();
            }
        }
        return new File(targetDir, "pack.mcmeta").isFile();
    }

    private static boolean stampMatches(File stamp, String expected) {
        if (!stamp.isFile()) return false;
        try {
            byte[] data = java.nio.file.Files.readAllBytes(stamp.toPath());
            return expected.equals(new String(data, "UTF-8").trim());
        } catch (Throwable t) {
            return false;
        }
    }

    private static void writeStamp(File stamp, String expected) {
        try {
            java.nio.file.Files.write(stamp.toPath(), expected.getBytes("UTF-8"));
        } catch (Throwable ignored) {
        }
    }

    private static void addUnique(List<File> list, Set<String> seen, File file) {
        if (file == null) return;
        try {
            String key = file.getCanonicalPath().toLowerCase(Locale.ROOT);
            if (seen.add(key)) {
                list.add(file);
            }
        } catch (Throwable t) {
            if (seen.add(file.getAbsolutePath())) {
                list.add(file);
            }
        }
    }
}
