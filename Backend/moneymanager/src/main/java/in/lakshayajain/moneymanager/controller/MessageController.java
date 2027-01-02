package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.MessageDTO;
import in.lakshayajain.moneymanager.service.MessageService;
import in.lakshayajain.moneymanager.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messages;
    private final ProfileService profiles;

    @PostMapping("/messages/parse")
    public MessageDTO parse(@Valid @RequestBody MessageDTO.Pasted pasted) {
        return messages.read(pasted.text(), profiles.getCurrentProfile());
    }
}
