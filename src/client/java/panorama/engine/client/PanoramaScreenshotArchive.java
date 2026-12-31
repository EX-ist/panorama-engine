package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
	private static final int MAX_COLLISION_ATTEMPTS = 32;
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
	 * Writes exactly six PNG faces in vanilla order (0 through 5) into a brand new file.
	 * The target is claimed atomically with CREATE_NEW, so an existing archive is never
	 * overwritten and no temporary rename is needed.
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
		long highest = highestExistingSequence(directory);
		for (int attempt = 0; attempt < MAX_COLLISION_ATTEMPTS; attempt++) {
			Path target = directory.resolve(sequenceName(highest + 1L));
			OutputStream raw;
			try {
				raw = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
			} catch (FileAlreadyExistsException collision) {
				highest++;
				continue;
			}

			boolean success = false;
			try {
				try (ZipOutputStream zip = new ZipOutputStream(raw)) {
					for (int index = 0; index < FACE_COUNT; index++) {
						ZipEntry entry = new ZipEntry(entryName(index));
						entry.setTime(0L);
						zip.putNextEntry(entry);
						try (InputStream face = Files.newInputStream(pngFaces.get(index))) {
							face.transferTo(zip);
						}
						zip.closeEntry();
					}
				}
				success = true;
			} finally {
				if (!success) {
					Files.deleteIfExists(target);
				}
			}
			return target;
		}
		throw new IOException("Could not find a free screenshot file name in " + directory);
	}

	static String entryName(int face) {
		if (face < 0 || face >= FACE_COUNT) {
			throw new IllegalArgumentException("face index " + face);
		}
		return String.format(Locale.ROOT, "panorama_%d.png", face);
	}

	private static String sequenceName(long number) {
		return String.format(Locale.ROOT, PREFIX + "%04d.zip", number);
	}

	private static long highestExistingSequence(Path directory) throws IOException {
		long highest = 0L;
		try (Stream<Path> entries = Files.list(directory)) {
			List<String> names = new ArrayList<>(entries.map(path -> path.getFileName().toString()).toList());
			for (String name : names) {
				Matcher matcher = EXISTING.matcher(name);
				if (matcher.matches()) {
					try {
						highest = Math.max(highest, Long.parseLong(matcher.group(1)));
					} catch (NumberFormatException ignored) {
					}
				}
			}
		}
		return highest;
	}
}