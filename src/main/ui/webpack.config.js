const path = require("path");
const HtmlWebpackPlugin = require("html-webpack-plugin");

module.exports = {
  entry: "./src/index.tsx",
  output: {
    path: path.resolve(__dirname, "dist"),
    // Stable entry name for Jetty StaticAssetServlet mappings.
    filename: "bundle.js",
    chunkFilename: "chunk.[name].[contenthash:8].js",
    publicPath: "auto",
    clean: true,
  },
  resolve: {
    extensions: [".ts", ".tsx", ".js"],
  },
  module: {
    rules: [
      { test: /\.tsx?$/, use: "ts-loader", exclude: /node_modules/ },
      { test: /\.css$/, use: ["style-loader", "css-loader"] },
    ],
  },
  optimization: {
    // Only split async (React.lazy) imports so entry stays a single bundle.js.
    splitChunks: {
      chunks: "async",
      cacheGroups: {
        recharts: {
          test: /[\\/]node_modules[\\/](recharts|lodash|victory-vendor|d3-)[\\/]/,
          name: "recharts",
          chunks: "async",
          priority: 10,
        },
        defaultVendors: {
          test: /[\\/]node_modules[\\/]/,
          name: "vendors",
          chunks: "async",
          priority: 5,
        },
      },
    },
  },
  plugins: [
    new HtmlWebpackPlugin({
      template: "./src/index.html",
      filename: "index.html",
    }),
  ],
};
