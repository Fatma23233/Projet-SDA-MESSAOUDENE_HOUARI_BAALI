import javax.tools.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * Compile tout le projet route-planning.
 * Usage : java Compile.java [sourceDir] [outputDir]
 */
public class Compile {
    public static void main(String[] args) throws Exception {
        String srcDir = args.length > 0 ? args[0] : "src/main/java";
        String outDir = args.length > 1 ? args[1] : "build";

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            System.err.println("Pas de compilateur Java trouvé. Installez le JDK.");
            System.exit(1);
        }

        Files.createDirectories(Paths.get(outDir));

        // Trouver tous les .java
        List<File> sources;
        try (Stream<Path> walk = Files.walk(Paths.get(srcDir))) {
            sources = walk.filter(p -> p.toString().endsWith(".java"))
                          .map(Path::toFile)
                          .collect(Collectors.toList());
        }

        System.out.printf("Compilation de %d fichiers...%n", sources.size());

        StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, null);
        Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(sources);

        List<String> options = Arrays.asList("-d", outDir, "-sourcepath", srcDir);
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();

        JavaCompiler.CompilationTask task = compiler.getTask(null, fm, diagnostics, options, null, units);
        boolean success = task.call();
        fm.close();

        if (!success) {
            System.err.println("ERREUR de compilation :");
            for (Diagnostic<?> d : diagnostics.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR) {
                    System.err.printf("  line %d: %s%n",
                        d.getLineNumber(), d.getMessage(null));
                }
            }
            System.exit(1);
        }

        System.out.println("Compilation OK — " + sources.size() + " fichiers dans " + outDir + "/");
    }
}
