package ca.canada.inspection.pcr;

import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * The reads of a sample that carry an oligo, kept for the whole run ({@link ReadLevelCaller.ReadEvidence}): the read
 * IDs of the read-level search are {@code read_<n>}, so they are kept as their numbers, sorted, 4 bytes a read rather
 * than a string of its own in a hash set (#184: a set of strings held about 0.33 bytes of heap per byte of a sample's
 * baited reads, for every sample, until the reports). It reads as the set of the IDs it was made from.
 */
final class ReadIds extends AbstractSet<String> {

    private static final String PREFIX = "read_";

    private final int[] numbers;

    private ReadIds(int[] numbers) {
        this.numbers = numbers;
    }

    /** {@code ids} as compact as they can be: numbers when every ID is {@code read_<n>} as written, a copy otherwise. */
    static Set<String> of(Set<String> ids) {
        if (ids instanceof ReadIds compact) {
            return compact;
        }
        int[] numbers = new int[ids.size()];
        int i = 0;
        for (String id : ids) {
            int number = numberOf(id);
            if (number < 0) {
                return Set.copyOf(ids);
            }
            numbers[i++] = number;
        }
        Arrays.sort(numbers);
        return new ReadIds(numbers);
    }

    /** The number of {@code read_<n>}, written as {@link Integer#toString} writes it; -1 for any other ID. */
    private static int numberOf(Object id) {
        if (!(id instanceof String text) || !text.startsWith(PREFIX) || text.length() == PREFIX.length()
                || text.length() > PREFIX.length() + 10) {
            return -1;
        }
        try {
            int number = Integer.parseInt(text, PREFIX.length(), text.length(), 10);
            return number >= 0 && text.equals(PREFIX + number) ? number : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public boolean contains(Object id) {
        int number = numberOf(id);
        return number >= 0 && Arrays.binarySearch(numbers, number) >= 0;
    }

    @Override
    public Iterator<String> iterator() {
        return new Iterator<>() {
            private int next;

            @Override
            public boolean hasNext() {
                return next < numbers.length;
            }

            @Override
            public String next() {
                if (next >= numbers.length) {
                    throw new NoSuchElementException();
                }
                return PREFIX + numbers[next++];
            }
        };
    }

    @Override
    public int size() {
        return numbers.length;
    }
}
