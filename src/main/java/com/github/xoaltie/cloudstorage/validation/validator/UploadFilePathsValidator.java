package com.github.xoaltie.cloudstorage.validation.validator;

import com.github.xoaltie.cloudstorage.validation.annotation.UploadFilePaths;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.regex.Pattern;

public class UploadFilePathsValidator implements ConstraintValidator<UploadFilePaths, List<MultipartFile>> {
    private static final Pattern FILE_PATH_PATTERN = Pattern.compile("\\A(?=.{1,1000}\\z)(?:(?!\\s++(?:/|\\z))(?!\\.++(?:/|\\z))[^<>:\"/\\\\|?*]{1,255}+(?:/(?!\\z)|\\z))+\\z");

    @Override
    public boolean isValid(List<MultipartFile> objects, ConstraintValidatorContext context) {
        if (objects == null || objects.isEmpty()) {
            return true;
        }

        for (MultipartFile object : objects) {
            if (object == null) {
                return false;
            }

            String objectPath = object.getOriginalFilename();
            if (objectPath == null || !FILE_PATH_PATTERN.matcher(objectPath).matches()) {
                return false;
            }
        }

        return true;
    }
}
