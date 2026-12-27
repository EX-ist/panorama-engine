package panorama.engine.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Pure-Java checks for panorama screenshot naming/writing. Run main without Minecraft. */
public final class PanoramaScreenshotHarness {
	private static int checks;

	private static void check(boolean condition, String message) {
		checks++;
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	public static void main(String[] args) throws Exception {
		check(PanoramaScreenshotArchive.nextFileName(List.of()).equals("panorama-screenshot-0001.zip"), "empty folder starts at 0001");
		check(PanoramaScreenshotArchive.nextFileName(List.of("panorama-screenshot-0001.zip", "foo.zip")).equals("panorama-screenshot-0002.zip"), "next after one");
		check(PanoramaScreenshotArchive.nextFileName(List.of("panorama-screenshot-0002.zip", "panorama-screenshot-0007.zip")).equals("panorama-screenshot-0008.zip"), "highest numeric suffix plus one");
		check(PanoramaScreenshotArchive.nextFileName(List.of("panorama-screenshot-9999.zip")).equals("panorama-screenshot-10000.zip"), "grows past four digits");
		check(PanoramaScreenshotArchive.nextFileName(List.of("PANORAMA-SCREENSHOT-0004.ZIP")).equals("panorama-screenshot-0005.zip"), "ignores case");
		check(PanoramaScreenshotArchive.nextFileName(List.of("panorama-screenshot-.zip", "panorama-screenshot-x.zip", "xpanorama-screenshot-0042.zip")).equals("panorama-screenshot-0001.zip"), "ignores unrelated names");
		check(PanoramaScreenshotArchive.nextFileName(List.of("panorama-screenshot-999999999999999999999999.zip")).equals("panorama-screenshot-0001.zip"), "ignores non-parseable very large number");
		for (int i = 0; i < 6; i++) {
			check(PanoramaScreenshotArchive.entryName(i).equals("panorama_" + i + ".png"), "entry order");
		}
		boolean rejected = false;
		try { PanoramaScreenshotArchive.entryName(6); } catch (IllegalArgumentException expected) { rejected = true; }
		check(rejected, "reject invalid face index");

		Path dir = Files.createTempDirectory("panorama-screenshot-harness-");
		try {
			List<Path> faces = new ArrayList<>();
			for (int i = 0; i < 6; i++) {
				Path face = dir.resolve("source" + i + ".png");
				Files.write(face, ("face-" + i).getBytes(StandardCharsets.UTF_8));
				faces.add(face);
			}
			Path first = PanoramaScreenshotArchive.writeNext(dir.resolve("out"), faces);
			check(first.getFileName().toString().equals("panorama-screenshot-0001.zip"), "first write name");
			byte[] firstBytes = Files.readAllBytes(first);
			List<String> names = new ArrayList<>();
			try (ZipFile zip = new ZipFile(first.toFile())) {
				Enumeration<? extends ZipEntry> entries = zip.entries();
				int i = 0;
				while (entries.hasMoreElements()) {
					ZipEntry entry = entries.nextElement();
					names.add(entry.getName());
					check(entry.getName().equals("panorama_" + i + ".png"), "zip entry face order");
					try (InputStream in = zip.getInputStream(entry)) {
						check(new String(in.readAllBytes(), StandardCharsets.UTF_8).equals("face-" + i), "zip entry bytes");
					}
					i++;
				}
				check(i == 6, "exactly six faces");
			}
			check(names.size() == 6, "six entries total");
			Path second = PanoramaScreenshotArchive.writeNext(dir.resolve("out"), faces);
			check(second.getFileName().toString().equals("panorama-screenshot-0002.zip"), "second write increments");
			check(java.util.Arrays.equals(firstBytes, Files.readAllBytes(first)), "existing archive is not overwritten");
			try (Stream<Path> leftover = Files.list(dir.resolve("out"))) {
				check(leftover.noneMatch(path -> path.getFileName().toString().endsWith(".part")), "no temp files left");
			}
			Path rejectedOut = dir.resolve("rejected");
			try { PanoramaScreenshotArchive.writeNext(rejectedOut, faces.subList(0, 5)); throw new AssertionError("five faces must fail"); }
			catch (IOException expected) { }
			check(!Files.exists(rejectedOut) || !Files.list(rejectedOut).findAny().isPresent(), "failed write leaves no archive");
		} finally {
			try (Stream<Path> walk = Files.walk(dir)) {
				walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
			}
		}
		System.out.println("PanoramaScreenshotHarness PASS " + checks + " checks");
	}
}
