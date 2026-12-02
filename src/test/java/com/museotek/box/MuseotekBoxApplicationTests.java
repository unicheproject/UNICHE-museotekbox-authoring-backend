package com.museotek.box;

import com.museotek.box.support.FakeIdentityProviderConfiguration;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

// Same setup as the MockMvc integration tests, so they all share one application context.
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FakeIdentityProviderConfiguration.class})
@ActiveProfiles("test")
class MuseotekBoxApplicationTests {

    @Test
    void contextLoads() {
    }

}
