package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.ImportDTO;
import in.lakshayajain.moneymanager.service.ImportService;
import in.lakshayajain.moneymanager.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/imports")
public class ImportController {

    private final ImportService imports;
    private final ProfileService profiles;

    @PostMapping
    public Map<String, Long> start(@Valid @RequestBody ImportDTO.Start asked) {
        return Map.of("id", imports.start(asked, profiles.getCurrentProfile()));
    }

    @PostMapping("/{id}/rows")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rows(@PathVariable long id, @Valid @RequestBody ImportDTO.Rows rows) {
        imports.add(id, rows, profiles.getCurrentProfile());
    }

    @GetMapping("/{id}")
    public List<ImportDTO.Found> found(@PathVariable long id) {
        return imports.rows(id, profiles.getCurrentProfile());
    }

    @PostMapping("/{id}/confirm")
    public Map<String, Integer> confirm(@PathVariable long id, @Valid @RequestBody ImportDTO.Confirm picked) {
        return Map.of("added", imports.confirm(id, picked, profiles.getCurrentProfile()));
    }
}
