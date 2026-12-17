import hashlib,importlib.util,json,tempfile,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location('deployment_connection',Path(__file__).with_name('connect.py'))
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)

class PackageChannelTest(unittest.TestCase):
    def test_only_immutable_exact_snapshot_packages_are_accepted_without_throwing_on_stale_metadata(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);(root/'packages').mkdir();data=b'reviewed package';digest=hashlib.sha256(data).hexdigest();path=root/'packages'/(digest+'.tar.gz');path.write_bytes(data)
            expected={'server.mjs':'a'*64,'client-systems.mjs':None}
            ready={'snapshotId':'reviewed','sources':expected,'archiveSha256':digest,'archiveFile':f'packages/{digest}.tar.gz'}
            self.assertEqual(module.reviewed_archive(ready,expected,'reviewed',root),path)
            for change in [{'snapshotId':'previous'},{'sources':{}},{'archiveSha256':'bad'},{'archiveFile':'../../private.key'},{'archiveFile':'client-systems.tar.gz'}]:
                self.assertIsNone(module.reviewed_archive({**ready,**change},expected,'reviewed',root))
            # Replacing an unrelated work archive never invalidates the immutable reviewed file.
            (root/'client-systems.tar.gz').write_bytes(b'next package')
            self.assertEqual(module.reviewed_archive(ready,expected,'reviewed',root),path)
            path.write_bytes(b'corrupt');self.assertIsNone(module.reviewed_archive(ready,expected,'reviewed',root))

if __name__=='__main__':unittest.main()
