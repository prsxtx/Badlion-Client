import hashlib, importlib.util, tempfile, unittest, zipfile
from pathlib import Path

spec = importlib.util.spec_from_file_location('client_delta', Path(__file__).resolve().parents[1] / 'tools/build-client-delta.py')
delta = importlib.util.module_from_spec(spec); spec.loader.exec_module(delta)

class ClientDeltaTest(unittest.TestCase):
    def test_insertion_changed_entry_and_central_directory_reconstruct_exact_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory); base, target = root/'old.jar', root/'new.jar'
            with zipfile.ZipFile(base, 'w') as archive:
                archive.writestr('kept', b'unchanged' * 10000)
                archive.writestr('changed', b'old')
                archive.writestr('moved', b'also unchanged' * 100)
            with zipfile.ZipFile(target, 'w') as archive:
                archive.writestr('added', b'inserted before old data')
                archive.writestr('kept', b'unchanged' * 10000)
                archive.writestr('changed', b'a new longer value')
                archive.writestr('moved', b'also unchanged' * 100)
            plan = delta.build_plan(base, target); old, new = base.read_bytes(), target.read_bytes()
            reconstructed = bytearray()
            for operation in plan['operations']:
                data = old if operation['kind'] == 'copy' else new
                block = data[operation['offset']:operation['offset']+operation['length']]
                self.assertEqual(hashlib.sha256(block).hexdigest(), operation['sha256'])
                reconstructed.extend(block)
            self.assertEqual(bytes(reconstructed), new)
            delta.verify_plan(plan, base, target)
            plan['operations'][0]['sha256'] = '0' * 64
            with self.assertRaises(ValueError): delta.verify_plan(plan, base, target)
            plan = delta.build_plan(base, target)
            self.assertGreater(sum(op['length'] for op in plan['operations'] if op['kind'] == 'copy'), 80000)
            self.assertEqual(plan, delta.build_plan(base, target))

if __name__ == '__main__': unittest.main()
