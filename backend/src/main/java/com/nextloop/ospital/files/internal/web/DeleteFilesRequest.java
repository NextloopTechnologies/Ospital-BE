package com.nextloop.ospital.files.internal.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.HashSet;
import java.util.List;

/** Body of DELETE /file/bulkDelete: 1 to 10 different keys (messages as the PoC). */
public record DeleteFilesRequest(
    @NotNull(message = "fileNames must be an array")
        @Size.List({
          @Size(min = 1, message = "At least one file must be provided."),
          @Size(max = 10, message = "You can delete a maximum of 10 files at once.")
        })
        List<String> fileNames) {

  @JsonIgnore
  @AssertTrue(message = "Duplicate file names are not allowed.")
  public boolean isWithoutDuplicates() {
    return fileNames == null || new HashSet<>(fileNames).size() == fileNames.size();
  }
}
