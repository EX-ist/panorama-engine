package panorama.engine.client;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Saves six ordered cube faces as a new zip in the user's panorama folder. Pure Java so the
 * naming, ordering and no-overwrite rules can be tested without a Minecraft client.
 */
final class PanoramaScreenshotArchive {
	static final String PREFIX = "panorama-screenshot-";
	static final int FACE_COUNT = 6;
	private static final Pattern EXISTING = Pattern.compile(Pattern.quote(PREFIX) + "(\\d+)\\.zip", Pattern.CASE_INSENSITIVE);

	private PanoramaScreenshotArchive() {
	}

	/** The next free sequential file name, zero-padded to at least four digits. */
	static String nextFileName(Iterable<String> existingNames) {
		long highest = 0L;
		for (String name : existingNames) {
			Matcher matcher = EXISTING.matcher(name);
			if (matcher.matches()) {
				try {
					highest = Math.max(highest, Long.parseLong(matcher.group(1)));
				} catch (NumberFormatException ignored) {
					// A huge numeric suffix cannot be the last number we wrote; ignore it.
				}
			}
		}
		return String.format(Locale.ROOT, PREFIX + "%04d.zip", highest + 1L);
	}

	/**
	 * Writes exactly six PNG faces in vanilla order (0 through 5) using a temporary file in
	 * the destination directory, then moves it into place without replacing an existing zip.
	 */
	static Path writeNext(Path directory, List<Path> pngFaces) throws IOException {
		if (pngFaces.size() != FACE_COUNT) {
			throw new IOException("A panorama screenshot needs exactly 6 faces, got " + pngFaces.size());
		}
		for (Path face : pngFaces) {
			if (face == null || !Files.isRegularFile(face)) {
				throw new IOException("Missing panorama screenshot face: " + face);
			}
		}

		Files.createDirectories(directory);
		Path temporary = Files.createTempFile(directory, ".panorama-screenshot-", ".zip.part");
		try {
			try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
				for (int index = 0; index < FACE_COUNT; index++) {
					ZipEntry entry = new ZipEntry(entryName(index));
					entry.setTime(0L);
					zip.putNextEntry(entry);
					Files.copy(pngFaces.get(index), zip);
					zip.closeEntry();
				}
			}

			List<String> existing = existingNames(directory);
			for (int attempt = 0; attempt < 32; attempt++) {
				Path target = directory.resolve(nextFileName(existing));
				try {
					Files.move(temporary, target);
					return target;
				} catch (FileAlreadyExistsException collision) {
					existing.add(target.getFileName().toString());
				}
			}
			throw new IOException("Could not find a free screenshot file name in " + directory);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	static String entryName(int face) {
		if (face < 0 || face >= FACE_COUNT) {
			throw new IllegalArgumentException("face index " + face);
		}
		return String.format(Locale.ROOT, "panorama_%d.png", face);
	}

	private static List<String> existingNames(Path directory) throws IOException {
		try (Stream<Path> entries = Files.list(directory)) {
			return new ArrayList<>(entries.map(path -> path.getFileName().toString()).toList());
		}
	}
}
