package me.noynto.eosa.jewel;

import me.noynto.eosa.shared.ImageId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JewelTest {

    @Test
    void listsWhatIsMissingInTheOrderItIsCompleted() {
        assertEquals(List.of(Jewel.Requirement.NAME, Jewel.Requirement.CATEGORY, Jewel.Requirement.TAGLINE,
                Jewel.Requirement.PRICE, Jewel.Requirement.IMAGE), new Jewel().missingForPublication());
    }

    @Test
    void nothingIsMissingFromACompleteJewel() {
        Jewel jewel = new Jewel();
        jewel.setName("Aurore");
        jewel.setCategory(JewelCategory.NECKLACE);
        jewel.setTagline("Pierre de lune");
        jewel.setPrice(new BigDecimal("45"));
        jewel.setImageIds(List.of(new ImageId("i")));

        assertEquals(List.of(), jewel.missingForPublication());
    }
}
