package com.backend.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.backend.entity.IndividualEntity;
import com.backend.entity.IndividualImageEntity;
import com.backend.mapper.IndividualImageMapper;
import com.backend.mapper.IndividualMapper;
import com.backend.security.CurrentUsername;

@Service
public class IndividualImageService {

    private static final Logger log = LoggerFactory.getLogger(IndividualImageService.class);
    private static final String THUMBNAIL_SUFFIX = "_thumb.jpg";
    private static final long MAX_FILE_SIZE = 5L * 1024L * 1024L;
    private static final int MAX_FILES_PER_INDIVIDUAL = 10;
    private static final Set<String> HEIC_CONTENT_TYPES = Set.of(
        "image/heic",
        "image/heif",
        "image/heic-sequence",
        "image/heif-sequence"
    );
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "image/jpeg",
        "image/png",
        "image/webp",
        "image/heic",
        "image/heif",
        "image/heic-sequence",
        "image/heif-sequence"
    );
    private static final Map<String, String> CONTENT_TYPE_EXTENSIONS = Map.of(
        "image/jpeg", ".jpg",
        "image/png", ".png",
        "image/webp", ".webp",
        "image/heic", ".jpg",
        "image/heif", ".jpg",
        "image/heic-sequence", ".jpg",
        "image/heif-sequence", ".jpg"
    );

    private final IndividualImageMapper individualImageMapper;
    private final IndividualMapper individualMapper;
    private final ImageThumbnailGenerator thumbnailGenerator;
    private final Path uploadBaseDir;

    public IndividualImageService(
        IndividualImageMapper individualImageMapper,
        IndividualMapper individualMapper,
        ImageThumbnailGenerator thumbnailGenerator,
        @Value("${app.upload.base-dir}") String uploadBaseDir
    ) {
        this.individualImageMapper = individualImageMapper;
        this.individualMapper = individualMapper;
        this.thumbnailGenerator = thumbnailGenerator;
        this.uploadBaseDir = Paths.get(uploadBaseDir).toAbsolutePath().normalize();
    }

    public List<IndividualImageEntity> getImages(String speciesId, String individualId) {
        ensureIndividualExists(speciesId, individualId);
        return individualImageMapper.findByIndividual(speciesId, individualId);
    }

    public IndividualImageEntity uploadImage(
        String speciesId,
        String individualId,
        MultipartFile file,
        Boolean isPrimary,
        Integer sortOrder,
        String createdBy
    ) {
        ensureIndividualExists(speciesId, individualId);
        validateUpload(file);

        int existingCount = individualImageMapper.countByIndividual(speciesId, individualId);
        if (existingCount >= MAX_FILES_PER_INDIVIDUAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "画像は最大10件までです");
        }

        String extension = resolveExtension(file);
        String storedContentType = resolveStoredContentType(file);
        Long imageId = individualImageMapper.nextImageId();
        String fileName = buildImageFileName(speciesId, individualId, imageId, extension);
        String relativePath = Paths.get("individuals", speciesId, individualId, fileName).toString().replace('\\', '/');
        Path destination = uploadBaseDir.resolve(relativePath).normalize();
        ensureDestination(destination);
        saveFile(file, destination);

        boolean shouldBePrimary = shouldBePrimary(speciesId, individualId, isPrimary);
        if (shouldBePrimary) {
            individualImageMapper.clearPrimaryByIndividual(speciesId, individualId);
        }

        IndividualImageEntity image = new IndividualImageEntity();
        image.setImageId(imageId);
        image.setSpeciesId(speciesId);
        image.setIndividualId(individualId);
        image.setStoragePath(relativePath);
        image.setPublicUrl(buildPublicUrl(relativePath));
        image.setThumbnailUrl(createThumbnail(relativePath, storedContentType));
        image.setFileName(fileName);
        image.setContentType(storedContentType);
        image.setFileSize(fileSize(destination));
        image.setSortOrder(sortOrder != null ? sortOrder : individualImageMapper.nextSortOrder(speciesId, individualId));
        image.setIsPrimary(shouldBePrimary);
        image.setCreateUser(CurrentUsername.getOrSystem());
        image.setUpdateUser(CurrentUsername.getOrSystem());

        individualImageMapper.insert(image);
        IndividualImageEntity created = individualImageMapper.findByStoragePath(relativePath);
        if (created == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "image creation result could not be loaded");
        }
        return created;
    }

    public IndividualImageEntity replaceImage(
        String speciesId,
        String individualId,
        Long imageId,
        MultipartFile file,
        Boolean isPrimary,
        String updatedBy
    ) {
        validateUpload(file);
        IndividualImageEntity existing = getAndValidateImage(speciesId, individualId, imageId);

        String extension = resolveExtension(file);
        String storedContentType = resolveStoredContentType(file);
        String newFileName = buildImageFileName(speciesId, individualId, imageId, extension);
        String relativePath = Paths.get("individuals", speciesId, individualId, newFileName).toString().replace('\\', '/');
        Path destination = uploadBaseDir.resolve(relativePath).normalize();
        ensureDestination(destination);
        saveFile(file, destination);

        boolean finalPrimary = existing.getIsPrimary();
        if (isPrimary != null) {
            finalPrimary = isPrimary;
        }
        if (finalPrimary) {
            individualImageMapper.clearPrimaryByIndividual(speciesId, individualId);
        }

        individualImageMapper.updateImageFile(
            imageId,
            relativePath,
            buildPublicUrl(relativePath),
            createThumbnail(relativePath, storedContentType),
            newFileName,
            storedContentType,
            fileSize(destination),
            finalPrimary,
            CurrentUsername.getOrSystem()
        );

        // 拡張子が同じ場合は同じパスに上書き保存しているため、削除すると差し替えた画像が消えてしまう
        Path oldPath = uploadBaseDir.resolve(existing.getStoragePath()).normalize();
        if (!oldPath.equals(destination)) {
            deleteFileQuietly(oldPath);
        }
        return individualImageMapper.findByImageId(imageId);
    }

    public void deleteImage(String speciesId, String individualId, Long imageId) {
        IndividualImageEntity existing = getAndValidateImage(speciesId, individualId, imageId);
        individualImageMapper.deleteByImageId(imageId);
        deleteImageFiles(existing);

        if (Boolean.TRUE.equals(existing.getIsPrimary())) {
            List<IndividualImageEntity> remaining = individualImageMapper.findByIndividual(speciesId, individualId);
            if (!remaining.isEmpty()) {
                individualImageMapper.clearPrimaryByIndividual(speciesId, individualId);
                individualImageMapper.setPrimaryByImageId(remaining.get(0).getImageId(), null);
            }
        }
    }

    public void deleteImagesByIndividual(String speciesId, String individualId) {
        List<IndividualImageEntity> images = individualImageMapper.findByIndividual(speciesId, individualId);
        for (IndividualImageEntity image : images) {
            individualImageMapper.deleteByImageId(image.getImageId());
            deleteImageFiles(image);
        }
    }

    /**
     * サムネイル未作成の画像についてサムネイルを生成する（既存画像の移行用）。
     * 生成できない形式（WebP 等）や元ファイルが無い画像はスキップする。
     *
     * @return 生成した件数
     */
    public int generateMissingThumbnails() {
        int generated = 0;
        for (IndividualImageEntity image : individualImageMapper.findWithoutThumbnail()) {
            if (!thumbnailGenerator.supports(image.getContentType())) {
                continue;
            }
            Path original = uploadBaseDir.resolve(image.getStoragePath()).normalize();
            if (!Files.exists(original)) {
                log.warn("Original image not found, skip thumbnail: imageId={}, path={}", image.getImageId(), original);
                continue;
            }
            String thumbnailUrl = createThumbnail(image.getStoragePath(), image.getContentType());
            if (thumbnailUrl != null) {
                individualImageMapper.updateThumbnailUrl(image.getImageId(), thumbnailUrl);
                generated++;
            }
        }
        return generated;
    }

    /**
     * 元画像からサムネイルを生成し、公開URLを返す。生成できない場合は null（一覧では元画像で代替表示）。
     * 画像差し替え時もファイル名が変わらないため、URLに生成時刻を付けてブラウザキャッシュを無効化する。
     */
    private String createThumbnail(String relativePath, String contentType) {
        String thumbnailRelativePath = toThumbnailRelativePath(relativePath);
        Path thumbnailPath = uploadBaseDir.resolve(thumbnailRelativePath).normalize();
        Path original = uploadBaseDir.resolve(relativePath).normalize();
        if (!thumbnailPath.startsWith(uploadBaseDir)
            || !thumbnailGenerator.supports(contentType)
            || !thumbnailGenerator.generate(original, thumbnailPath)) {
            deleteFileQuietly(thumbnailPath);
            return null;
        }
        return buildPublicUrl(thumbnailRelativePath) + "?v=" + System.currentTimeMillis();
    }

    private String toThumbnailRelativePath(String relativePath) {
        int dot = relativePath.lastIndexOf('.');
        int slash = relativePath.lastIndexOf('/');
        String base = dot > slash ? relativePath.substring(0, dot) : relativePath;
        return base + THUMBNAIL_SUFFIX;
    }

    private void deleteImageFiles(IndividualImageEntity image) {
        deleteFileQuietly(uploadBaseDir.resolve(image.getStoragePath()));
        deleteFileQuietly(uploadBaseDir.resolve(toThumbnailRelativePath(image.getStoragePath())));
    }

    public void setPrimaryImage(String speciesId, String individualId, Long imageId, String updatedBy) {
        getAndValidateImage(speciesId, individualId, imageId);
        individualImageMapper.clearPrimaryByIndividual(speciesId, individualId);
        individualImageMapper.setPrimaryByImageId(imageId, CurrentUsername.getOrSystem());
    }

    private IndividualImageEntity getAndValidateImage(String speciesId, String individualId, Long imageId) {
        IndividualImageEntity image = individualImageMapper.findByImageId(imageId);
        if (image == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "画像が見つかりません");
        }
        if (!speciesId.equals(image.getSpeciesId()) || !individualId.equals(image.getIndividualId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "個体キーと画像が一致しません");
        }
        return image;
    }

    private void ensureIndividualExists(String speciesId, String individualId) {
        IndividualEntity individual = individualMapper.findBySpeciesIdAndId(speciesId, individualId);
        if (individual == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "個体が見つかりません");
        }
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "画像ファイルが指定されていません");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "画像サイズは5MB以下にしてください");
        }
        if (!isAllowedUpload(file)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "許可されていない画像形式です");
        }
    }

    private String resolveExtension(MultipartFile file) {
        String contentType = normalizeContentType(file.getContentType());
        if (contentType != null) {
            String byMime = CONTENT_TYPE_EXTENSIONS.get(contentType);
            if (byMime != null) {
                return byMime;
            }
        }
        if (isHeicUpload(file)) {
            return ".jpg";
        }
        String original = file.getOriginalFilename();
        if (original != null) {
            int dot = original.lastIndexOf('.');
            if (dot >= 0) {
                return original.substring(dot).toLowerCase(Locale.ROOT);
            }
        }
        return ".bin";
    }

    private String buildImageFileName(String speciesId, String individualId, Long imageId, String extension) {
        return String.format(
            "%s_%s_%d%s",
            toSafeToken(speciesId),
            toSafeToken(individualId),
            imageId,
            extension
        );
    }

    private String toSafeToken(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    private boolean shouldBePrimary(String speciesId, String individualId, Boolean requestedPrimary) {
        if (Boolean.TRUE.equals(requestedPrimary)) {
            return true;
        }
        return individualImageMapper.countByIndividual(speciesId, individualId) == 0;
    }

    private String buildPublicUrl(String relativePath) {
        return "/media/" + relativePath;
    }

    private void ensureDestination(Path destination) {
        if (!destination.startsWith(uploadBaseDir)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不正な保存先です");
        }

        try {
            Files.createDirectories(destination.getParent());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "保存先ディレクトリの作成に失敗しました", e);
        }
    }

    private void saveFile(MultipartFile file, Path destination) {
        if (isHeicUpload(file)) {
            convertHeicToJpeg(file, destination);
            return;
        }
        copyFile(file, destination);
    }

    private void copyFile(MultipartFile file, Path destination) {
        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, destination, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "画像ファイルの保存に失敗しました", e);
        }
    }

    private void convertHeicToJpeg(MultipartFile file, Path destination) {
        Path tempInput = null;
        Path tempOutput = null;
        try {
            tempInput = Files.createTempFile("upload-heic-", ".heic");
            tempOutput = Files.createTempFile("upload-heic-converted-", ".jpg");
            file.transferTo(tempInput);

            runHeifConvert(tempInput, tempOutput);
            Files.move(tempOutput, destination, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | InterruptedException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "HEIC画像の変換に失敗しました", e);
        } finally {
            deleteFileQuietly(tempInput);
            deleteFileQuietly(tempOutput);
        }
    }

    private void runHeifConvert(Path input, Path output) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("heif-convert", input.toString(), output.toString())
            .redirectErrorStream(true)
            .start();

        String processOutput = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("heif-convert failed: " + processOutput);
        }
    }

    private String resolveStoredContentType(MultipartFile file) {
        if (isHeicUpload(file)) {
            return "image/jpeg";
        }
        return file.getContentType();
    }

    private boolean isAllowedUpload(MultipartFile file) {
        String contentType = normalizeContentType(file.getContentType());
        if (contentType == null) {
            return hasHeicExtension(file);
        }
        if (ALLOWED_CONTENT_TYPES.contains(contentType)) {
            return true;
        }
        return "application/octet-stream".equals(contentType) && hasHeicExtension(file);
    }

    private boolean isHeicUpload(MultipartFile file) {
        String contentType = normalizeContentType(file.getContentType());
        if (contentType != null && HEIC_CONTENT_TYPES.contains(contentType)) {
            return true;
        }
        return hasHeicExtension(file);
    }

    private boolean hasHeicExtension(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (original == null) {
            return false;
        }
        String lower = original.toLowerCase(Locale.ROOT);
        return lower.endsWith(".heic") || lower.endsWith(".heif");
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        return contentType.toLowerCase(Locale.ROOT).trim();
    }

    private long fileSize(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "保存後ファイルサイズの取得に失敗しました", e);
        }
    }

    private void deleteFileQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
