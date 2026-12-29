package dev.kotik.tv;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/** app_process: Verify PUBLIC_KEY.der SIGNATURE FILE. Prints VERIFIED when the signature is right. */
public final class Verify {
    private static byte[] read(String p) throws IOException { return Files.readAllBytes(Paths.get(p)); }

    public static void main(String[] a) {
        int r = 1;
        try {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(read(a[0]))));
            s.update(read(a[2]));
            if (s.verify(read(a[1]))) { r = 0; System.out.println("VERIFIED"); }
        } catch (Throwable t) { System.out.println("ERR " + t); }
        System.exit(r);
    }
}
