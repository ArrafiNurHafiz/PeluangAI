import unittest

from allocation import Candidate, allocate


class AllocationTests(unittest.TestCase):
    def test_fixed_shipping_requires_comparing_combinations(self):
        candidates = [Candidate("A", 100, 1, 500), Candidate("B", 100, 2, 0)]
        self.assertEqual(allocate(100, candidates, True), ([('B', 100, 2)], 200, 0))
        self.assertEqual(allocate(100, candidates, False), ([('B', 100, 2)], 200, 0))

    def test_fixed_shipping_charged_once_per_selected_slot(self):
        candidates = [Candidate("A", 50, 10, 50), Candidate("B", 100, 10, 200)]
        self.assertEqual(allocate(120, candidates, True),
                         ([('A', 50, 10), ('B', 70, 10)], 1450, 0))

    def test_fixed_shipping_limit_and_validation(self):
        with self.assertRaises(ValueError):
            allocate(1, [Candidate(str(i), 1, 1, 1) for i in range(17)], True)
        with self.assertRaises(ValueError):
            allocate(1, [Candidate('A', 1, 1, -1)], True)

    def test_replanning_and_shortage(self):
        candidates = [Candidate("A", 150, 10000), Candidate("B", 200, 10000),
                      Candidate("C", 100, 10000), Candidate("D", 80, 10000)]
        self.assertEqual(allocate(300, candidates, True), ([('A', 150, 10000), ('B', 150, 10000)], 3000000, 0))
        self.assertEqual(allocate(300, candidates[:1] + candidates[2:], True),
                         ([('A', 150, 10000), ('C', 100, 10000), ('D', 50, 10000)], 3000000, 0))
        self.assertEqual(allocate(300, candidates[2:], True)[2], 120)

    def test_inclusive_rates_have_no_combination_limit(self):
        offers = [Candidate(f"S{i:02d}", 1, 10) for i in reversed(range(20))]
        offers.append(Candidate("Z", 30, 12))
        rows, total, shortage = allocate(21, offers, True)
        self.assertEqual(rows, [(f"S{i:02d}", 1, 10) for i in range(20)] + [("Z", 1, 12)])
        self.assertEqual((total, shortage), (212, 0))
        self.assertEqual(allocate(21, offers, False), ([("Z", 21, 12)], 252, 0))

    def test_single_supplier_and_ordering(self):
        candidates = [Candidate("B", 300, 11), Candidate("A", 300, 10)]
        self.assertEqual(allocate(300, candidates, False), ([('A', 300, 10)], 3000, 0))
        self.assertEqual(allocate(300, [Candidate("A", 150, 10)], False), ([], 0, 300))

    def test_invalid_input_and_duplicates(self):
        for quantity in (0, -1, 100001, True):
            with self.assertRaises(ValueError):
                allocate(quantity, [], True)
        for candidates in ([Candidate("A", -1, 1)], [Candidate("A", 1, -1)],
                           [Candidate("A", 1, 1), Candidate("A", 1, 1)]):
            with self.assertRaises(ValueError):
                allocate(1, candidates, True)


if __name__ == "__main__":
    unittest.main()
