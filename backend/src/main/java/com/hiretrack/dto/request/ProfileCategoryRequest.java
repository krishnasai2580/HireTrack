package com.hiretrack.dto.request;

import com.hiretrack.entity.ProfileCategory;
import jakarta.validation.constraints.NotNull;

public record ProfileCategoryRequest(@NotNull ProfileCategory profileCategory) { }
