import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

/** Local use only. No signing keys, personal profiles or APKs are collected by this tool. */
public final class LocalSigner {
    static X509Certificate verified(File apk) throws Exception {
        var result = new ApkVerifier.Builder(apk).build().verify();
        if (!result.isVerified() || result.getSignerCertificates().size()!=1)
            throw new IOException("Invalid Android signature " + result.getErrors());
        if (!result.isVerifiedUsingV2Scheme()) throw new IOException("APK requires signing scheme v2");
        System.out.println("Verified " + apk.getName() + "  v2 " + result.isVerifiedUsingV2Scheme() +
            "  v3 " + result.isVerifiedUsingV3Scheme());
        return result.getSignerCertificates().get(0);
    }
    public static void main(String[] args) throws Exception {
        if(args.length==1) { verified(new File(args[0])); return; }
        if(args.length!=4) throw new IllegalArgumentException("base.apk local-unsigned.apk app.keystore signed.apk");
        var ref=verified(new File(args[0]));
        var passwords = new BufferedReader(new InputStreamReader(System.in));
        var ks = KeyStore.getInstance(new File(args[2]),passwords.readLine().toCharArray());
        var alias = ks.getCertificateAlias(ref);
        if (alias==null) throw new IOException("Different signing certificate");
        var key = (PrivateKey)ks.getKey(alias,passwords.readLine().toCharArray());
        var config = new ApkSigner.SignerConfig.Builder("NOCTURNE",key,List.of(ref)).build();
        var output = new File(args[3]);
        if(output.exists()) throw new IOException("Output APK already exists");
        new ApkSigner.Builder(List.of(config)).setInputApk(new File(args[1])).setOutputApk(output)
            .setMinSdkVersion(26).setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true)
            .setV4SigningEnabled(false).build().sign();
        if(!ref.equals(verified(output))) throw new IOException("Signer identity mismatch");
        System.out.println("Same Android certificate as base");
    }
}
