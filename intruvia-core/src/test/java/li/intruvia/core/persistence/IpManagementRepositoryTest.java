// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.persistence;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class IpManagementRepositoryTest {
	@Test
	public void requiresNonblankBoundedCommentWithoutControlCharacters() {
		assertEquals("Reviewed as a false positive", IpManagementRepository.validateComment(
				"  Reviewed as a false positive  "));
		assertEquals("😀".repeat(500), IpManagementRepository.validateComment("😀".repeat(500)));
		assertThrows(IllegalArgumentException.class, () -> IpManagementRepository.validateComment(null));
		assertThrows(IllegalArgumentException.class, () -> IpManagementRepository.validateComment("  "));
		assertThrows(IllegalArgumentException.class, () -> IpManagementRepository.validateComment("line\nbreak"));
		assertThrows(IllegalArgumentException.class,
				() -> IpManagementRepository.validateComment("x".repeat(501)));
	}
}