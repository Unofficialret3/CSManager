"""Pure missing-seed scheduling; no population results influence allocation."""


def missing_ranges(count, retained, size):
    """Yield contiguous missing index ranges without crossing retained units."""
    if type(count) is not int or count < 1 or type(size) is not int or not 1 <= size <= 1000 or any(
            type(i) is not int or not 0 <= i < count for i in retained):
        raise ValueError('Invalid arm indices or chunk size')
    ranges = []
    index = 0
    while index < count:
        if index in retained:
            index += 1
            continue
        first = index
        while index < count and index not in retained and index - first < size:
            index += 1
        ranges.append((first, index - first))
    return ranges
