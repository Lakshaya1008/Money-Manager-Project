package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/transactions")
public class TransactionController {

    private final TransactionService transactions;

    @PostMapping
    public ResponseEntity<TransactionDTO> add(@Valid @RequestBody TransactionDTO dto) {
        TransactionDTO saved;
        try {
            saved = transactions.add(dto);
        } catch (DataIntegrityViolationException e) {
            // the same save sent twice at once: the other one got there first, so answer with it
            if (dto.requestKey() == null) {
                throw e;
            }
            saved = transactions.saved(dto.requestKey()).orElseThrow(() -> e);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /** Only what is sent is changed. */
    @PutMapping("/{id}")
    public TransactionDTO update(@PathVariable Long id, @Valid @RequestBody TransactionDTO dto) {
        return transactions.update(id, dto);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        transactions.delete(id);
        return ResponseEntity.noContent().build();
    }
}
