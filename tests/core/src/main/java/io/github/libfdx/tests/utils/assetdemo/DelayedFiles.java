package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.DefaultFdx;
import io.github.libfdx.Fdx;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.files.FileHandle;
import io.github.libfdx.files.FileLocation;
import io.github.libfdx.files.FileMetadata;
import io.github.libfdx.files.FileSystem;
import io.github.libfdx.files.watch.FileWatch;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/** Starts real reads immediately. Tests choose when the application may receive the bytes. */
public final class DelayedFiles implements FileSystem {
    private final FileSystem delegate;
    private final List<Read> delayed = new ArrayList<>();

    DelayedFiles(FileSystem delegate) {
        this.delegate = delegate;
    }

    Fdx withDelays(Fdx fdx) {
        return new DefaultFdx(fdx.app(), fdx.displays(), fdx.graphics(), fdx.input(), this,
                fdx.storage(), fdx.network(), fdx.audio(), fdx.logger());
    }

    public Read hold(String path) {
        Read read = new Read(delegate.internal(path));
        delayed.add(read);
        return read;
    }

    @Override
    public FileHandle internal(String path) {
        for (int i = 0; i < delayed.size(); i++) {
            Read read = delayed.get(i);
            if (read.path().equals(path)) return read;
        }
        return delegate.internal(path);
    }

    @Override
    public FileHandle classpath(String path) {
        return delegate.classpath(path);
    }

    @Override
    public FileHandle local(String path) {
        return delegate.local(path);
    }

    @Override
    public FileHandle external(String path) {
        return delegate.external(path);
    }

    @Override
    public FileHandle cache(String path) {
        return delegate.cache(path);
    }

    @Override
    public FileHandle temp(String prefix, String suffix) {
        return delegate.temp(prefix, suffix);
    }

    @Override
    public FdxFuture<FileWatch> watch(FileHandle file) {
        return delegate.watch(file);
    }

    @Override
    public ProviderId providerId() {
        return delegate.providerId();
    }

    @Override
    public <T> T as() {
        return delegate.as();
    }

    public static final class Read implements FileHandle {
        private final FileHandle file;
        private final FdxFuture<Void> released = FdxFuture.pending();
        private volatile int count;

        private Read(FileHandle file) {
            this.file = file;
        }

        public int count() {
            return count;
        }

        public void release() {
            if (!released.isDone()) released.complete(null);
        }

        @Override
        public synchronized FdxFuture<byte[]> readBytes() {
            count++;
            FdxFuture<byte[]> result = FdxFuture.pending();
            FdxFuture<byte[]> read = file.readBytes();
            released.onSuccess(ignored -> read.onSuccess(result::complete).onFailure(result::completeExceptionally));
            return result;
        }

        @Override
        public FileLocation location() {
            return file.location();
        }

        @Override
        public String path() {
            return file.path();
        }

        @Override
        public String name() {
            return file.name();
        }

        @Override
        public String extension() {
            return file.extension();
        }

        @Override
        public FileHandle parent() {
            return file.parent();
        }

        @Override
        public FileHandle child(String path) {
            return file.child(path);
        }

        @Override
        public boolean exists() {
            return file.exists();
        }

        @Override
        public boolean isDirectory() {
            return file.isDirectory();
        }

        @Override
        public FdxFuture<FileMetadata> metadata() {
            return file.metadata();
        }

        @Override
        public FdxFuture<String> readString(Charset charset) {
            return file.readString(charset);
        }

        @Override
        public FdxFuture<Void> writeBytes(byte[] bytes, boolean append) {
            return file.writeBytes(bytes, append);
        }

        @Override
        public FdxFuture<Void> writeString(String text, Charset charset, boolean append) {
            return file.writeString(text, charset, append);
        }

    }

}
