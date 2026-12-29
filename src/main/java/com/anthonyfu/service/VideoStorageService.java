package com.anthonyfu.service;

import org.reactivestreams.Publisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;

/**
 * 統一管理影片實體檔案的存放位置：
 * - 預設情況下，內建範例影片與後台上傳的影片都存放在同一個資料夾（app.video.upload-dir，預設 src/main/resources/videos）
 * - 找不到時會再退回 classpath:videos/ 尋找（供打包成 jar 部署、無法寫入該路徑時的備援）
 */
@Service
public class VideoStorageService {

	public static final Set<String> ALLOWED_EXTENSIONS = Set.of("mp4", "webm", "ogg", "mov", "mkv", "avi", "flv", "wmv");

	private static final String CLASSPATH_LOCATION = "classpath:videos/";

	private final ResourcePatternResolver resourcePatternResolver;
	private final Path uploadDir;

	public VideoStorageService(
			ResourcePatternResolver resourcePatternResolver,
			@Value("${app.video.upload-dir:src/main/resources/videos}") String uploadDir
	) {
		this.resourcePatternResolver = resourcePatternResolver;
		this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
	}

	/** 依檔名尋找影片資源：優先找外部上傳資料夾，找不到再找內建 classpath 影片；都找不到則回傳空 */
	public Mono<Resource> resolve(String filename) {
		return Mono.fromCallable(() -> {
			Path uploaded = resolveSafely(filename);
			if (Files.exists(uploaded)) {
				return (Resource) new FileSystemResource(uploaded);
			}
			Resource classpathResource = resourcePatternResolver.getResource(CLASSPATH_LOCATION + filename);
			return classpathResource.exists() ? classpathResource : null;
		}).subscribeOn(Schedulers.boundedElastic());
	}

	/** 將上傳的檔案寫入外部上傳資料夾 */
	public Mono<Void> save(FilePart file, String targetFilename) {
		return Mono.fromCallable(() -> {
			Files.createDirectories(uploadDir);
			return resolveSafely(targetFilename);
		}).subscribeOn(Schedulers.boundedElastic()).flatMap(file::transferTo);
	}

	/** 將串流內容寫入外部上傳資料夾；先寫到暫存檔，全部完成才換成正式檔名，不會留下只有一半的影片 */
	public Mono<Void> save(Publisher<DataBuffer> content, String targetFilename) {
		return Mono.fromCallable(() -> {
			Files.createDirectories(uploadDir);
			return resolveSafely(targetFilename + ".part");
		}).subscribeOn(Schedulers.boundedElastic())
				.flatMap(part -> DataBufferUtils.write(content, part)
						.then(Mono.<Void>fromCallable(() -> {
							Files.move(part, resolveSafely(targetFilename), StandardCopyOption.REPLACE_EXISTING);
							return null;
						}).subscribeOn(Schedulers.boundedElastic()))
						.onErrorResume(e -> delete(targetFilename + ".part").then(Mono.error(e))));
	}

	/** 刪除外部上傳資料夾中的檔案（內建 classpath 範例影片不可刪除）*/
	public Mono<Void> delete(String filename) {
		return Mono.fromRunnable(() -> {
			try {
				Files.deleteIfExists(resolveSafely(filename));
			} catch (IOException e) {
				throw new RuntimeException("刪除影片檔案失敗: " + filename, e);
			}
		}).subscribeOn(Schedulers.boundedElastic()).then();
	}

	/** 去除路徑分隔符與特殊字元，避免路徑穿越或非法檔名 */
	public String sanitizeFilename(String rawName) {
		String base = Paths.get(rawName == null ? "" : rawName).getFileName().toString();
		return base.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	public boolean isAllowedExtension(String filename) {
		int dot = filename.lastIndexOf('.');
		return dot > 0 && ALLOWED_EXTENSIONS.contains(filename.substring(dot + 1).toLowerCase());
	}

	public long sizeOf(Resource resource) {
		try {
			return resource.contentLength();
		} catch (IOException e) {
			return 0L;
		}
	}

	/** 確保解析後的路徑仍位於 uploadDir 底下，避免 "../" 之類的路徑穿越攻擊 */
	private Path resolveSafely(String filename) {
		Path resolved = uploadDir.resolve(filename).normalize();
		if (!resolved.startsWith(uploadDir)) {
			throw new SecurityException("非法的檔名: " + filename);
		}
		return resolved;
	}
}
